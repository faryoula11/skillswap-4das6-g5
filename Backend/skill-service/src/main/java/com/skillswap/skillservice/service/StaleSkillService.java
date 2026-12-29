package com.skillswap.skillservice.service;

import com.skillswap.skillservice.dto.StaleSkillsReportResponse;
import com.skillswap.skillservice.dto.StaleUserSkillResponse;
import com.skillswap.skillservice.dto.UserSkillResponse;
import com.skillswap.skillservice.exception.BadRequestException;
import com.skillswap.skillservice.exception.ForbiddenException;
import com.skillswap.skillservice.model.OfferFreshnessStatus;
import com.skillswap.skillservice.model.SkillType;
import com.skillswap.skillservice.model.UserSkill;
import com.skillswap.skillservice.repository.SkillEndorsementRepository;
import com.skillswap.skillservice.repository.UserSkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * Détection des offres inactives / « fantômes » et rafraîchissement de disponibilité.
 * Complète le Soft Delete existant en restant strictement dans le périmètre UserSkill.
 */
@Service
@Transactional
public class StaleSkillService {

    private final UserSkillRepository userSkillRepository;
    private final SkillEndorsementRepository endorsementRepository;
    private final UserSkillService userSkillService;

    public StaleSkillService(UserSkillRepository userSkillRepository,
                             SkillEndorsementRepository endorsementRepository,
                             UserSkillService userSkillService) {
        this.userSkillRepository = userSkillRepository;
        this.endorsementRepository = endorsementRepository;
        this.userSkillService = userSkillService;
    }

    @Transactional(readOnly = true)
    public StaleSkillsReportResponse getMyStaleOffers(String userId, int thresholdDays) {
        int safeDays = clampDays(thresholdDays);
        List<UserSkill> activeOffered = userSkillRepository.findByUserIdAndActiveTrue(userId).stream()
            .filter(us -> us.getType() == SkillType.OFFERED)
            .toList();
        return buildReport(activeOffered, safeDays);
    }

    @Transactional(readOnly = true)
    public StaleSkillsReportResponse getGlobalStaleOffers(int thresholdDays) {
        int safeDays = clampDays(thresholdDays);
        List<UserSkill> activeOffered = userSkillRepository.findByTypeAndActiveTrue(SkillType.OFFERED);
        return buildReport(activeOffered, safeDays);
    }

    public UserSkillResponse refreshOffer(Long userSkillId, String currentUserId, boolean isAdmin) {
        UserSkill userSkill = userSkillService.findUserSkillOrThrow(userSkillId);

        if (!userSkill.getUserId().equals(currentUserId) && !isAdmin) {
            throw new ForbiddenException("Accès refusé : seul le propriétaire ou un administrateur peut actualiser cette offre.");
        }
        if (!userSkill.isActive()) {
            throw new BadRequestException("Impossible d'actualiser une offre archivée.");
        }
        if (userSkill.getType() != SkillType.OFFERED) {
            throw new BadRequestException("Seules les compétences proposées (OFFERED) peuvent être confirmées.");
        }

        userSkill.touch();
        UserSkill saved = userSkillRepository.save(userSkill);
        return userSkillService.mapToResponse(saved);
    }

    private StaleSkillsReportResponse buildReport(List<UserSkill> activeOffered, int thresholdDays) {
        Instant now = Instant.now();
        int agingThreshold = thresholdDays > 0 ? Math.max(1, (thresholdDays * 2) / 3) : 0;

        List<StaleUserSkillResponse> items = activeOffered.stream()
            .map(us -> toStaleItem(us, now, thresholdDays, agingThreshold))
            .sorted(Comparator.comparingLong(StaleUserSkillResponse::daysSinceUpdate).reversed()
                .thenComparing(StaleUserSkillResponse::skillName))
            .toList();

        int staleCount = (int) items.stream().filter(i -> i.freshnessStatus() == OfferFreshnessStatus.STALE).count();
        int agingCount = (int) items.stream().filter(i -> i.freshnessStatus() == OfferFreshnessStatus.AGING).count();
        int freshCount = (int) items.stream().filter(i -> i.freshnessStatus() == OfferFreshnessStatus.FRESH).count();

        return new StaleSkillsReportResponse(
            thresholdDays,
            items.size(),
            staleCount,
            agingCount,
            freshCount,
            items
        );
    }

    private StaleUserSkillResponse toStaleItem(UserSkill us, Instant now, int thresholdDays, int agingThreshold) {
        Instant refDate = us.getUpdatedAt() != null ? us.getUpdatedAt() : us.getCreatedAt();
        long daysSince = Math.max(0L, ChronoUnit.DAYS.between(refDate, now));
        long endorsements = endorsementRepository.countByUserSkillId(us.getId());

        OfferFreshnessStatus status;
        if (daysSince >= thresholdDays) {
            status = OfferFreshnessStatus.STALE;
        } else if (thresholdDays > 0 && daysSince >= agingThreshold) {
            status = OfferFreshnessStatus.AGING;
        } else {
            status = OfferFreshnessStatus.FRESH;
        }

        String suggestion = buildSuggestion(status, daysSince, endorsements);

        return new StaleUserSkillResponse(
            us.getId(),
            us.getUserId(),
            us.getSkill().getId(),
            us.getSkill().getName(),
            us.getSkill().getCategory().getName(),
            us.getLevel(),
            refDate,
            daysSince,
            endorsements,
            status,
            status.getLabel(),
            suggestion
        );
    }

    private String buildSuggestion(OfferFreshnessStatus status, long daysSince, long endorsements) {
        return switch (status) {
            case STALE -> endorsements == 0
                ? "Aucune mise à jour depuis " + daysSince + " jour(s) et aucune recommandation reçue : confirme ta disponibilité ou archive cette offre."
                : "Aucune mise à jour depuis " + daysSince + " jour(s) : clique sur « Confirmer » pour indiquer que tu es toujours disponible.";
            case AGING -> "Dernière vérification il y a " + daysSince + " jour(s) : pense à confirmer prochainement ta disponibilité.";
            case FRESH -> "Offre récente et à jour.";
        };
    }

    private int clampDays(int thresholdDays) {
        return Math.max(0, Math.min(thresholdDays, 365));
    }
}
