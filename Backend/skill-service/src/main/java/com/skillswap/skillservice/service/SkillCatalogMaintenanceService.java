package com.skillswap.skillservice.service;

import com.skillswap.skillservice.dto.SkillDuplicateCandidateResponse;
import com.skillswap.skillservice.dto.SkillMergeResponse;
import com.skillswap.skillservice.dto.SkillResponse;
import com.skillswap.skillservice.exception.BadRequestException;
import com.skillswap.skillservice.exception.ResourceNotFoundException;
import com.skillswap.skillservice.model.Skill;
import com.skillswap.skillservice.model.SkillEndorsement;
import com.skillswap.skillservice.model.SkillLevel;
import com.skillswap.skillservice.model.UserSkill;
import com.skillswap.skillservice.producer.UserSkillProducer;
import com.skillswap.skillservice.repository.SkillEndorsementRepository;
import com.skillswap.skillservice.repository.SkillPrerequisiteRepository;
import com.skillswap.skillservice.repository.SkillRepository;
import com.skillswap.skillservice.repository.UserSkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Maintenance avancée du catalogue (ADMIN) :
 * - Détection lexicale des compétences similaires / doublons potentiels (normalisation + Levenshtein)
 * - Fusion transactionnelle propre avec réaffectation des UserSkill, migration des endorsements et fusion des notes.
 */
@Service
@Transactional
public class SkillCatalogMaintenanceService {

    private final SkillRepository skillRepository;
    private final UserSkillRepository userSkillRepository;
    private final SkillEndorsementRepository endorsementRepository;
    private final SkillPrerequisiteRepository prerequisiteRepository;
    private final UserSkillProducer userSkillProducer;

    public SkillCatalogMaintenanceService(SkillRepository skillRepository,
                                          UserSkillRepository userSkillRepository,
                                          SkillEndorsementRepository endorsementRepository,
                                          SkillPrerequisiteRepository prerequisiteRepository,
                                          UserSkillProducer userSkillProducer) {
        this.skillRepository = skillRepository;
        this.userSkillRepository = userSkillRepository;
        this.endorsementRepository = endorsementRepository;
        this.prerequisiteRepository = prerequisiteRepository;
        this.userSkillProducer = userSkillProducer;
    }

    @Transactional(readOnly = true)
    public List<SkillDuplicateCandidateResponse> detectPotentialDuplicates() {
        List<Skill> skills = skillRepository.findAll().stream()
            .sorted(Comparator.comparing(Skill::getId))
            .toList();

        List<SkillDuplicateCandidateResponse> candidates = new ArrayList<>();

        for (int i = 0; i < skills.size(); i++) {
            Skill target = skills.get(i);
            String normTarget = normalize(target.getName());
            if (normTarget.isEmpty()) continue;

            for (int j = i + 1; j < skills.size(); j++) {
                Skill source = skills.get(j);
                String normSource = normalize(source.getName());
                if (normSource.isEmpty()) continue;

                int score = computeSimilarity(normTarget, normSource);
                if (score >= 72) {
                    String reason;
                    if (normTarget.equals(normSource)) {
                        reason = "Noms identiques après normalisation (espaces, accents ou ponctuation).";
                    } else if (normSource.contains(normTarget) || normTarget.contains(normSource)) {
                        reason = "Un nom est inclus dans l'autre (variante ou version probable).";
                    } else {
                        reason = "Orthographe très proche (distance de Levenshtein, " + score + "% de similarité).";
                    }
                    candidates.add(new SkillDuplicateCandidateResponse(
                        source.getId(),
                        source.getName(),
                        target.getId(),
                        target.getName(),
                        score,
                        reason
                    ));
                }
            }
        }

        candidates.sort(Comparator.comparingInt(SkillDuplicateCandidateResponse::similarityScore).reversed());
        return candidates;
    }

    public SkillMergeResponse mergeSkills(Long sourceSkillId, Long targetSkillId) {
        if (sourceSkillId.equals(targetSkillId)) {
            throw new BadRequestException("Impossible de fusionner une compétence avec elle-même.");
        }

        Skill source = skillRepository.findById(sourceSkillId)
            .orElseThrow(() -> new ResourceNotFoundException("Compétence source introuvable : " + sourceSkillId));
        Skill target = skillRepository.findById(targetSkillId)
            .orElseThrow(() -> new ResourceNotFoundException("Compétence cible introuvable : " + targetSkillId));

        String sourceName = source.getName();
        List<UserSkill> sourceDeclarations = userSkillRepository.findBySkillId(sourceSkillId);

        int reassigned = 0;
        int merged = 0;
        int migratedEndorsements = 0;

        for (UserSkill sourceUs : sourceDeclarations) {
            boolean wasActive = sourceUs.isActive();
            if (wasActive) {
                userSkillProducer.publishUserSkillDeleted(sourceUs);
            }

            Optional<UserSkill> targetExistingOpt = userSkillRepository.findByUserIdAndSkillIdAndType(
                sourceUs.getUserId(), targetSkillId, sourceUs.getType()
            );

            if (targetExistingOpt.isEmpty()) {
                sourceUs.setSkill(target);
                UserSkill savedReassigned = userSkillRepository.save(sourceUs);
                if (savedReassigned.isActive()) {
                    userSkillProducer.publishUserSkillCreated(savedReassigned);
                }
                reassigned++;
            } else {
                UserSkill targetUs = targetExistingOpt.get();
                // Conserver le statut actif si au moins l'un des deux est actif + niveau le plus élevé
                if (sourceUs.isActive() && !targetUs.isActive()) {
                    targetUs.activate();
                }
                if (levelRank(sourceUs.getLevel()) > levelRank(targetUs.getLevel())) {
                    targetUs.setLevel(sourceUs.getLevel());
                }
                UserSkill savedTargetUs = userSkillRepository.save(targetUs);
                if (savedTargetUs.isActive()) {
                    userSkillProducer.publishUserSkillCreated(savedTargetUs);
                }

                // Migrer les endorsements sans doublon d'endorser
                List<SkillEndorsement> endorsements = endorsementRepository.findByUserSkillIdOrderByCreatedAtDesc(sourceUs.getId());
                for (SkillEndorsement e : endorsements) {
                    if (!endorsementRepository.existsByUserSkillIdAndEndorserUserId(targetUs.getId(), e.getEndorserUserId())) {
                        e.setUserSkill(targetUs);
                        endorsementRepository.save(e);
                        migratedEndorsements++;
                    } else {
                        endorsementRepository.delete(e);
                    }
                }
                endorsementRepository.flush();
                userSkillRepository.delete(sourceUs);
                merged++;
            }
        }

        // Fusionner les statistiques d'avis reçus
        target.mergeRatingsFrom(source);
        Skill savedTarget = skillRepository.save(target);

        userSkillRepository.flush();
        prerequisiteRepository.deleteBySkillIdOrPrerequisiteSkillId(sourceSkillId, sourceSkillId);
        prerequisiteRepository.flush();
        skillRepository.delete(source);
        skillRepository.flush();

        SkillResponse targetDto = new SkillResponse(
            savedTarget.getId(),
            savedTarget.getName(),
            savedTarget.getDescription(),
            savedTarget.getCategory().getId(),
            savedTarget.getCategory().getName(),
            savedTarget.getAverageRating(),
            savedTarget.getRatingCount()
        );

        return new SkillMergeResponse(
            sourceSkillId,
            sourceName,
            savedTarget.getId(),
            savedTarget.getName(),
            reassigned,
            merged,
            migratedEndorsements,
            targetDto
        );
    }

    private String normalize(String input) {
        if (input == null) return "";
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "");
        return decomposed.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private int computeSimilarity(String a, String b) {
        if (a.equals(b)) return 100;
        if (a.length() >= 4 && b.length() >= 4 && (a.contains(b) || b.contains(a))) {
            double ratio = (double) Math.min(a.length(), b.length()) / Math.max(a.length(), b.length());
            return Math.max(78, (int) Math.round(ratio * 100));
        }
        int dist = levenshtein(a, b);
        int maxLen = Math.max(a.length(), b.length());
        if (maxLen == 0) return 0;
        return (int) Math.round((1.0 - ((double) dist / maxLen)) * 100.0);
    }

    private int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] curr = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            curr[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[b.length()];
    }

    private int levelRank(SkillLevel level) {
        if (level == null) return 0;
        return switch (level) {
            case EXPERT -> 3;
            case INTERMEDIATE -> 2;
            case BEGINNER -> 1;
        };
    }
}
