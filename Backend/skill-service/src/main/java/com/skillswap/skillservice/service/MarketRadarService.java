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
 * Radar Offre / Demande + Score interne de Rareté Pédagogique (skill-service).
 * Calcule uniquement sur les données internes de skill-service :
 * - Déséquilibre WANTED / OFFERED
 * - Rareté pédagogique pondérée par le niveau réel des mentors (EXPERT=3, INTERMEDIATE=2, BEGINNER=1).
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
        Map<Long, Long> weightedExpertiseMap = new HashMap<>();

        for (UserSkill us : activeUserSkills) {
            Long sid = us.getSkill().getId();
            if (us.getType() == SkillType.OFFERED) {
                offeredMap.merge(sid, 1L, Long::sum);
                long weight = switch (us.getLevel()) {
                    case EXPERT -> 3L;
                    case INTERMEDIATE -> 2L;
                    case BEGINNER -> 1L;
                };
                weightedExpertiseMap.merge(sid, weight, Long::sum);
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
                expertMap.getOrDefault(s.getId(), 0L),
                weightedExpertiseMap.getOrDefault(s.getId(), 0L)
            ))
            .sorted(Comparator
                .comparingDouble(SkillMarketMetricResponse::tensionIndex).reversed()
                .thenComparingInt(m -> -m.pedagogicalRarityScore())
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

    private SkillMarketMetricResponse computeMetric(Skill skill, long offered, long wanted,
                                                    long experts, long weightedExpertise) {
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
            recommendation = wanted + " membre(s) veulent l'apprendre et aucun mentor ne la propose encore.";
        } else {
            rawTension = wanted / (double) offered;
            if (rawTension >= 2.0) {
                status = MarketStatus.PENURIE_CRITIQUE;
                multiplier = 1.5;
                recommendation = wanted + " demandes pour seulement " + offered + " mentor(s) : les mentors sont très attendus.";
            } else if (rawTension > 1.0) {
                status = MarketStatus.HAUTE_DEMANDE;
                multiplier = 1.25;
                recommendation = wanted + " membres veulent l'apprendre pour " + offered + " mentor(s).";
            } else if (wanted > 0 && rawTension >= 0.5) {
                status = MarketStatus.EQUILIBRE;
                multiplier = 1.0;
                recommendation = "Autant de demandes que de mentors.";
            } else {
                status = MarketStatus.SATURE;
                multiplier = 1.0;
                recommendation = offered + " mentor(s) disponibles : facile de trouver quelqu'un.";
            }
        }

        // Score interne de rareté pédagogique (0 à 100) : pénalise l'absence de mentors EXPERT
        int rarityScore = computePedagogicalRarityScore(offered, experts, weightedExpertise);
        String rarityLabel = rarityLabelOf(rarityScore);
        double roundedTension = Math.round(rawTension * 100.0) / 100.0;

        return new SkillMarketMetricResponse(
            skill.getId(),
            skill.getName(),
            skill.getCategory().getName(),
            offered,
            wanted,
            experts,
            roundedTension,
            rarityScore,
            rarityLabel,
            status,
            multiplier,
            recommendation
        );
    }

    private int computePedagogicalRarityScore(long offered, long experts, long weightedExpertise) {
        if (offered == 0) {
            return 100;
        }
        // Capacité cible d'expertise = 12 pts (ex: 4 mentors EXPERT = rareté 0)
        int baseRarity = (int) Math.max(0, Math.round((1.0 - Math.min(1.0, weightedExpertise / 12.0)) * 85.0));
        int noExpertPenalty = (experts == 0) ? 15 : 0;
        return Math.min(100, baseRarity + noExpertPenalty);
    }

    private String rarityLabelOf(int score) {
        if (score >= 80) return "Très rare";
        if (score >= 55) return "Rare";
        if (score >= 30) return "Modérée";
        return "Abondante";
    }
}
