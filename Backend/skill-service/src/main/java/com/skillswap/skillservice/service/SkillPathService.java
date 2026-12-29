package com.skillswap.skillservice.service;

import com.skillswap.skillservice.dto.SkillPathResponse;
import com.skillswap.skillservice.dto.SkillPathStepResponse;
import com.skillswap.skillservice.dto.SkillPrerequisiteRequest;
import com.skillswap.skillservice.exception.BadRequestException;
import com.skillswap.skillservice.exception.ConflictException;
import com.skillswap.skillservice.exception.ResourceNotFoundException;
import com.skillswap.skillservice.model.Skill;
import com.skillswap.skillservice.model.SkillPrerequisite;
import com.skillswap.skillservice.model.SkillType;
import com.skillswap.skillservice.model.UserSkill;
import com.skillswap.skillservice.repository.SkillPrerequisiteRepository;
import com.skillswap.skillservice.repository.SkillRepository;
import com.skillswap.skillservice.repository.UserSkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gestion du graphe de prérequis pédagogiques (SkillPath) interne au catalogue MySQL.
 *
 * Complémentaire (sans recouvrement) avec recommendation-service (MS7) :
 * - SkillPath : ordre pédagogique déterministe du catalogue (« pour apprendre X, connaître Y »)
 * - MS7 (Neo4j) : filtrage collaboratif probabiliste basé sur l'historique comportemental.
 */
@Service
@Transactional
public class SkillPathService {

    private final SkillRepository skillRepository;
    private final SkillPrerequisiteRepository prerequisiteRepository;
    private final UserSkillRepository userSkillRepository;

    public SkillPathService(SkillRepository skillRepository,
                            SkillPrerequisiteRepository prerequisiteRepository,
                            UserSkillRepository userSkillRepository) {
        this.skillRepository = skillRepository;
        this.prerequisiteRepository = prerequisiteRepository;
        this.userSkillRepository = userSkillRepository;
    }

    @Transactional(readOnly = true)
    public SkillPathResponse getSkillPath(Long skillId, String optionalUserId) {
        Skill target = skillRepository.findById(skillId)
            .orElseThrow(() -> new ResourceNotFoundException("Compétence introuvable avec l'identifiant " + skillId));

        Set<Long> masteredSkillIds = loadMasteredSkillIds(optionalUserId);

        // Charger toutes les relations de prérequis pour résoudre récursivement la chaîne sans N+1
        List<SkillPrerequisite> allLinks = prerequisiteRepository.findAll();
        Map<Long, List<SkillPrerequisite>> prereqsBySkill = new HashMap<>();
        for (SkillPrerequisite link : allLinks) {
            prereqsBySkill
                .computeIfAbsent(link.getSkill().getId(), k -> new ArrayList<>())
                .add(link);
        }

        // Parcours en profondeur (post-ordre) : place d'abord les fondations puis les prérequis directs
        Map<Long, SkillPrerequisite> orderedPrerequisites = new LinkedHashMap<>();
        Set<Long> visiting = new HashSet<>();
        collectPrerequisitesPostOrder(skillId, prereqsBySkill, visiting, orderedPrerequisites);

        List<SkillPathStepResponse> prerequisiteSteps = new ArrayList<>();
        int stepIndex = 1;
        int masteredCount = 0;
        for (SkillPrerequisite link : orderedPrerequisites.values()) {
            Skill prereq = link.getPrerequisiteSkill();
            boolean mastered = masteredSkillIds.contains(prereq.getId());
            if (mastered) {
                masteredCount++;
            }
            prerequisiteSteps.add(new SkillPathStepResponse(
                stepIndex++,
                prereq.getId(),
                prereq.getName(),
                prereq.getCategory().getName(),
                link.getReason(),
                link.isMandatory(),
                mastered
            ));
        }

        // Compétences directement débloquées après celle-ci
        List<SkillPrerequisite> unlockedLinks = prerequisiteRepository.findByPrerequisiteSkillIdOrderByIdAsc(skillId);
        List<SkillPathStepResponse> nextSteps = new ArrayList<>();
        int nextOrder = 1;
        for (SkillPrerequisite link : unlockedLinks) {
            Skill next = link.getSkill();
            nextSteps.add(new SkillPathStepResponse(
                nextOrder++,
                next.getId(),
                next.getName(),
                next.getCategory().getName(),
                link.getReason(),
                link.isMandatory(),
                masteredSkillIds.contains(next.getId())
            ));
        }

        int totalPrereqs = prerequisiteSteps.size();
        int readinessPercent = totalPrereqs == 0
            ? 100
            : (int) Math.round((masteredCount * 100.0) / totalPrereqs);

        String readinessMessage = buildReadinessMessage(totalPrereqs, masteredCount, optionalUserId != null);

        return new SkillPathResponse(
            target.getId(),
            target.getName(),
            target.getCategory().getName(),
            totalPrereqs,
            masteredCount,
            readinessPercent,
            readinessMessage,
            prerequisiteSteps,
            nextSteps
        );
    }

    public SkillPathResponse addPrerequisite(Long skillId, SkillPrerequisiteRequest request, String optionalUserId) {
        Long prereqId = request.getPrerequisiteSkillId();
        if (skillId.equals(prereqId)) {
            throw new BadRequestException("Une compétence ne peut pas être son propre prérequis.");
        }

        Skill target = skillRepository.findById(skillId)
            .orElseThrow(() -> new ResourceNotFoundException("Compétence cible introuvable : " + skillId));
        Skill prereq = skillRepository.findById(prereqId)
            .orElseThrow(() -> new ResourceNotFoundException("Compétence prérequise introuvable : " + prereqId));

        if (prerequisiteRepository.existsBySkillIdAndPrerequisiteSkillId(skillId, prereqId)) {
            throw new ConflictException(
                "« " + prereq.getName() + " » est déjà enregistré comme prérequis de « " + target.getName() + " »."
            );
        }

        // Vérification anti-cycle : vérifier que `target` n'est pas déjà un ancêtre de `prereq`
        if (wouldCreateCycle(skillId, prereqId)) {
            throw new BadRequestException(
                "Ajout impossible : cela créerait un cycle dans le parcours entre « "
                    + target.getName() + " » et « " + prereq.getName() + " »."
            );
        }

        String cleanReason = (request.getReason() != null && !request.getReason().isBlank())
            ? request.getReason().trim()
            : "Base conseillée avant d'aborder " + target.getName() + ".";

        prerequisiteRepository.save(new SkillPrerequisite(target, prereq, cleanReason, request.isMandatory()));
        return getSkillPath(skillId, optionalUserId);
    }

    public void removePrerequisite(Long skillId, Long prerequisiteSkillId) {
        SkillPrerequisite link = prerequisiteRepository
            .findBySkillIdAndPrerequisiteSkillId(skillId, prerequisiteSkillId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Lien de prérequis introuvable entre la compétence " + skillId + " et " + prerequisiteSkillId
            ));
        prerequisiteRepository.delete(link);
    }

    private void collectPrerequisitesPostOrder(Long currentSkillId,
                                               Map<Long, List<SkillPrerequisite>> prereqsBySkill,
                                               Set<Long> visiting,
                                               Map<Long, SkillPrerequisite> ordered) {
        if (!visiting.add(currentSkillId)) {
            return;
        }
        List<SkillPrerequisite> direct = prereqsBySkill.getOrDefault(currentSkillId, Collections.emptyList());
        for (SkillPrerequisite link : direct) {
            Long prereqId = link.getPrerequisiteSkill().getId();
            collectPrerequisitesPostOrder(prereqId, prereqsBySkill, visiting, ordered);
            ordered.putIfAbsent(prereqId, link);
        }
        visiting.remove(currentSkillId);
    }

    private boolean wouldCreateCycle(Long targetSkillId, Long candidatePrereqId) {
        List<SkillPrerequisite> allLinks = prerequisiteRepository.findAll();
        Map<Long, List<Long>> graph = new HashMap<>();
        for (SkillPrerequisite link : allLinks) {
            graph.computeIfAbsent(link.getSkill().getId(), k -> new ArrayList<>())
                .add(link.getPrerequisiteSkill().getId());
        }

        // BFS depuis candidatePrereqId : si on atteint targetSkillId, ajouter target -> candidatePrereq ferme un cycle
        Deque<Long> queue = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        queue.add(candidatePrereqId);
        visited.add(candidatePrereqId);

        while (!queue.isEmpty()) {
            Long current = queue.poll();
            for (Long prereq : graph.getOrDefault(current, Collections.emptyList())) {
                if (prereq.equals(targetSkillId)) {
                    return true;
                }
                if (visited.add(prereq)) {
                    queue.add(prereq);
                }
            }
        }
        return false;
    }

    private Set<Long> loadMasteredSkillIds(String optionalUserId) {
        if (optionalUserId == null || optionalUserId.isBlank()) {
            return Collections.emptySet();
        }
        return userSkillRepository.findByUserIdAndActiveTrue(optionalUserId).stream()
            .filter(us -> us.getType() == SkillType.OFFERED)
            .map(us -> us.getSkill().getId())
            .collect(Collectors.toSet());
    }

    private String buildReadinessMessage(int totalPrereqs, int masteredCount, boolean authenticated) {
        if (totalPrereqs == 0) {
            return "Accessible directement, aucun prérequis nécessaire.";
        }
        if (!authenticated) {
            return totalPrereqs + " étape(s) conseillée(s) avant de te lancer.";
        }
        if (masteredCount == totalPrereqs) {
            return "Tu maîtrises déjà tous les prérequis pour te lancer !";
        }
        if (masteredCount == 0) {
            return "Commence par les " + totalPrereqs + " étape(s) de base ci-dessous.";
        }
        return "Tu as déjà " + masteredCount + " prérequis sur " + totalPrereqs + " — encore un effort !";
    }
}
