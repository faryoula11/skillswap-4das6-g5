package com.skillswap.skillservice.service;

import com.skillswap.skillservice.dto.EndorsementItemResponse;
import com.skillswap.skillservice.dto.EndorsementRequest;
import com.skillswap.skillservice.dto.EndorsementSummaryResponse;
import com.skillswap.skillservice.dto.TopMentorResponse;
import com.skillswap.skillservice.exception.BadRequestException;
import com.skillswap.skillservice.exception.ConflictException;
import com.skillswap.skillservice.exception.ResourceNotFoundException;
import com.skillswap.skillservice.model.MentorBadge;
import com.skillswap.skillservice.model.SkillEndorsement;
import com.skillswap.skillservice.model.SkillLevel;
import com.skillswap.skillservice.model.SkillType;
import com.skillswap.skillservice.model.UserSkill;
import com.skillswap.skillservice.repository.SkillEndorsementRepository;
import com.skillswap.skillservice.repository.UserSkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Service de parrainage / endorsements entre pairs et calcul dynamique des badges Mentor.
 */
@Service
@Transactional
public class EndorsementService {

    private final SkillEndorsementRepository endorsementRepository;
    private final UserSkillRepository userSkillRepository;

    public EndorsementService(SkillEndorsementRepository endorsementRepository,
                              UserSkillRepository userSkillRepository) {
        this.endorsementRepository = endorsementRepository;
        this.userSkillRepository = userSkillRepository;
    }

    public EndorsementSummaryResponse endorseUserSkill(Long userSkillId,
                                                       String endorserUserId,
                                                       EndorsementRequest request) {
        UserSkill userSkill = userSkillRepository.findById(userSkillId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Déclaration de compétence introuvable avec l'identifiant " + userSkillId));

        if (!userSkill.isActive()) {
            throw new BadRequestException("Impossible de recommander une compétence désactivée.");
        }
        if (userSkill.getType() != SkillType.OFFERED) {
            throw new BadRequestException("Seules les compétences offertes (OFFERED) peuvent recevoir un endorsement.");
        }
        if (userSkill.getUserId().equals(endorserUserId)) {
            throw new BadRequestException("Vous ne pouvez pas recommander (endorser) votre propre compétence.");
        }
        if (endorsementRepository.existsByUserSkillIdAndEndorserUserId(userSkillId, endorserUserId)) {
            throw new ConflictException("Vous avez déjà recommandé cette compétence mentor.");
        }

        String cleanComment = (request != null && request.getComment() != null && !request.getComment().isBlank())
            ? request.getComment().trim()
            : null;

        endorsementRepository.save(new SkillEndorsement(userSkill, endorserUserId, cleanComment));
        return buildSummary(userSkill, endorserUserId);
    }

    public void removeEndorsement(Long userSkillId, String endorserUserId) {
        SkillEndorsement endorsement = endorsementRepository
            .findByUserSkillIdAndEndorserUserId(userSkillId, endorserUserId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Vous n'avez pas encore recommandé la compétence " + userSkillId + "."));
        endorsementRepository.delete(endorsement);
    }

    @Transactional(readOnly = true)
    public EndorsementSummaryResponse getEndorsements(Long userSkillId, String currentUserId) {
        UserSkill userSkill = userSkillRepository.findById(userSkillId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Déclaration de compétence introuvable avec l'identifiant " + userSkillId));
        return buildSummary(userSkill, currentUserId);
    }

    @Transactional(readOnly = true)
    public List<TopMentorResponse> getTopMentors(Long skillId, int limit) {
        return getTopMentors(skillId, limit, null);
    }

    @Transactional(readOnly = true)
    public List<TopMentorResponse> getTopMentors(Long skillId, int limit, String currentUserId) {
        int safeLimit = Math.max(1, Math.min(limit, 50));

        List<UserSkill> offeredSkills = (skillId != null)
            ? userSkillRepository.findBySkillIdAndTypeAndActiveTrue(skillId, SkillType.OFFERED)
            : userSkillRepository.findByTypeAndActiveTrue(SkillType.OFFERED);

        Map<Long, Long> countsByUserSkill = loadEndorsementCountsMap();
        Set<Long> endorsedByCurrentUser = (currentUserId != null && !currentUserId.isBlank())
            ? endorsementRepository.findEndorsedUserSkillIdsByEndorser(currentUserId)
            : Set.of();

        return offeredSkills.stream()
            .map(us -> {
                long count = countsByUserSkill.getOrDefault(us.getId(), 0L);
                MentorBadge badge = MentorBadge.fromEndorsementCount(count);
                return new TopMentorResponse(
                    us.getId(),
                    us.getUserId(),
                    us.getSkill().getId(),
                    us.getSkill().getName(),
                    us.getSkill().getCategory().getName(),
                    us.getLevel(),
                    count,
                    badge,
                    badge.getLabel(),
                    endorsedByCurrentUser.contains(us.getId())
                );
            })
            .sorted(Comparator
                .comparingLong(TopMentorResponse::endorsementCount).reversed()
                .thenComparingInt(m -> -levelRank(m.level()))
                .thenComparing(TopMentorResponse::skillName))
            .limit(safeLimit)
            .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> loadEndorsementCountsMap() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : endorsementRepository.countGroupedByUserSkillId()) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    private EndorsementSummaryResponse buildSummary(UserSkill userSkill, String currentUserId) {
        List<SkillEndorsement> list = endorsementRepository.findByUserSkillIdOrderByCreatedAtDesc(userSkill.getId());
        long count = list.size();
        MentorBadge badge = MentorBadge.fromEndorsementCount(count);
        boolean endorsedByMe = currentUserId != null && list.stream()
            .anyMatch(e -> currentUserId.equals(e.getEndorserUserId()));

        List<EndorsementItemResponse> items = list.stream()
            .map(e -> new EndorsementItemResponse(
                e.getId(),
                e.getEndorserUserId(),
                e.getComment(),
                e.getCreatedAt()
            ))
            .toList();

        return new EndorsementSummaryResponse(
            userSkill.getId(),
            userSkill.getUserId(),
            userSkill.getSkill().getName(),
            count,
            badge,
            badge.getLabel(),
            endorsedByMe,
            items
        );
    }

    private int levelRank(SkillLevel level) {
        if (level == null) {
            return 0;
        }
        return switch (level) {
            case EXPERT -> 3;
            case INTERMEDIATE -> 2;
            case BEGINNER -> 1;
        };
    }
}
