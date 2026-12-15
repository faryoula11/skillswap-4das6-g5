package com.skillswap.skillservice.service;

import com.skillswap.skillservice.dto.MarketRadarResponse;
import com.skillswap.skillservice.dto.SkillMarketMetricResponse;
import com.skillswap.skillservice.model.MarketStatus;
import com.skillswap.skillservice.model.Skill;
import com.skillswap.skillservice.model.SkillLevel;
import com.skillswap.skillservice.model.SkillType;
import com.skillswap.skillservice.model.UserSkill;
import com.skillswap.skillservice.repository.SkillRepository;
import com.skillswap.skillservice.repository.UserSkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Radar économique temps réel du marché SkillSwap :
 * analyse le déséquilibre Offre (OFFERED) / Demande (WANTED) par compétence,
 * détecte les pénuries de mentors et suggère un multiplicateur de crédit-temps.
 */
@Service
@Transactional(readOnly = true)
public class MarketRadarService {

    private final SkillRepository skillRepository;
    private final UserSkillRepository userSkillRepository;

    public MarketRadarService(SkillRepository skillRepository,
                              UserSkillRepository userSkillRepository) {
        this.skillRepository = skillRepository;
        this.userSkillRepository = userSkillRepository;
    }

    public MarketRadarResponse analyzeMarket(Long categoryId, MarketStatus statusFilter) {
        List<Skill> skills = skillRepository.findAll();
        List<UserSkill> activeUserSkills = userSkillRepository.findByActiveTrue();

        Map<Long, Long> offeredMap = new HashMap<>();
        Map<Long, Long> wantedMap = new HashMap<>();
        Map<Long, Long> expertMap = new HashMap<>();

        for (UserSkill us : activeUserSkills) {
            Long sid = us.getSkill().getId();
            if (us.getType() == SkillType.OFFERED) {
                offeredMap.merge(sid, 1L, Long::sum);
                if (us.getLevel() == SkillLevel.EXPERT) {
                    expertMap.merge(sid, 1L, Long::sum);
                }
            } else if (us.getType() == SkillType.WANTED) {
                wantedMap.merge(sid, 1L, Long::sum);
            }
        }

        List<SkillMarketMetricResponse> allMetrics = skills.stream()
            .filter(s -> categoryId == null || s.getCategory().getId().equals(categoryId))
            .map(s -> computeMetric(
                s,
                offeredMap.getOrDefault(s.getId(), 0L),
                wantedMap.getOrDefault(s.getId(), 0L),
                expertMap.getOrDefault(s.getId(), 0L)
            ))
            .sorted(Comparator
                .comparingDouble(SkillMarketMetricResponse::tensionIndex).reversed()
                .thenComparingLong(SkillMarketMetricResponse::wantedCount).reversed()
                .thenComparing(SkillMarketMetricResponse::skillName))
            .toList();

        long critical = allMetrics.stream().filter(m -> m.marketStatus() == MarketStatus.PENURIE_CRITIQUE).count();
        long highDemand = allMetrics.stream().filter(m -> m.marketStatus() == MarketStatus.HAUTE_DEMANDE).count();
        long balanced = allMetrics.stream().filter(m -> m.marketStatus() == MarketStatus.EQUILIBRE).count();
        long saturated = allMetrics.stream().filter(m -> m.marketStatus() == MarketStatus.SATURE).count();

        List<SkillMarketMetricResponse> filtered = (statusFilter != null)
            ? allMetrics.stream().filter(m -> m.marketStatus() == statusFilter).toList()
            : allMetrics;

        return new MarketRadarResponse(
            filtered.size(),
            critical,
            highDemand,
            balanced,
            saturated,
            filtered
        );
    }

    private SkillMarketMetricResponse computeMetric(Skill skill, long offered, long wanted, long experts) {
        double rawTension;
        MarketStatus status;
        double multiplier;
        String recommendation;

        if (offered == 0 && wanted == 0) {
            rawTension = 0.0;
            status = MarketStatus.INACTIF;
            multiplier = 1.0;
            recommendation = "Aucune déclaration active pour le moment.";
        } else if (offered == 0) {
            rawTension = wanted * 2.0;
            status = MarketStatus.PENURIE_CRITIQUE;
            multiplier = 1.5;
            recommendation = "Pénurie critique : " + wanted + " apprenant(s) sans aucun mentor ! Bonus 1.5x suggéré.";
        } else {
            rawTension = wanted / (double) offered;
            if (rawTension >= 2.0) {
                status = MarketStatus.PENURIE_CRITIQUE;
                multiplier = 1.5;
                recommendation = "Pénurie critique (" + wanted + " demandes pour " + offered + " mentor(s)) : bonus 1.5x suggéré.";
            } else if (rawTension > 1.0) {
                status = MarketStatus.HAUTE_DEMANDE;
                multiplier = 1.25;
                recommendation = "Forte demande : " + wanted + " apprenants pour " + offered + " mentor(s). Bonus 1.25x conseillé.";
            } else if (wanted > 0 && rawTension >= 0.5) {
                status = MarketStatus.EQUILIBRE;
                multiplier = 1.0;
                recommendation = "Marché équilibré : 1 crédit / heure standard.";
            } else {
                status = MarketStatus.SATURE;
                multiplier = 1.0;
                recommendation = "Offre abondante (" + offered + " mentor(s)) : mise en avant conseillée auprès des apprenants.";
            }
        }

        double roundedTension = Math.round(rawTension * 100.0) / 100.0;

        return new SkillMarketMetricResponse(
            skill.getId(),
            skill.getName(),
            skill.getCategory().getName(),
            offered,
            wanted,
            experts,
            roundedTension,
            status,
            multiplier,
            recommendation
        );
    }
}
