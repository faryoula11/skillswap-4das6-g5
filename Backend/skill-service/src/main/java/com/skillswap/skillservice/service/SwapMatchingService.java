package com.skillswap.skillservice.service;

import com.skillswap.skillservice.dto.SwapCircleResponse;
import com.skillswap.skillservice.dto.SwapHopResponse;
import com.skillswap.skillservice.dto.SwapMatchingResponse;
import com.skillswap.skillservice.model.MentorBadge;
import com.skillswap.skillservice.model.SkillLevel;
import com.skillswap.skillservice.model.SkillType;
import com.skillswap.skillservice.model.UserSkill;
import com.skillswap.skillservice.repository.UserSkillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Moteur de matching par graphe dirigé :
 * détecte les matchs directs mutuels (2-way : A ↔ B) ET les cercles d'échange triangulaires
 * (3-way : A → B → C → A) pour débloquer des échanges impossibles en 1-à-1.
 */
@Service
@Transactional(readOnly = true)
public class SwapMatchingService {

    private final UserSkillRepository userSkillRepository;
    private final EndorsementService endorsementService;

    public SwapMatchingService(UserSkillRepository userSkillRepository,
                               EndorsementService endorsementService) {
        this.userSkillRepository = userSkillRepository;
        this.endorsementService = endorsementService;
    }

    public SwapMatchingResponse findSwapCirclesForUser(String currentUserId, int maxCircles) {
        int limit = Math.max(1, Math.min(maxCircles, 30));

        List<UserSkill> activeSkills = userSkillRepository.findByActiveTrue();
        Map<Long, Long> endorsementCounts = endorsementService.loadEndorsementCountsMap();

        // Regrouper par utilisateur : compétences OFFERED et WANTED
        Map<String, List<UserSkill>> offeredByUser = new HashMap<>();
        Map<String, List<UserSkill>> wantedByUser = new HashMap<>();
        // Index rapide : skillId -> liste des UserSkill WANTED / OFFERED
        Map<Long, List<UserSkill>> wantedBySkillId = new HashMap<>();
        Map<Long, List<UserSkill>> offeredBySkillId = new HashMap<>();

        for (UserSkill us : activeSkills) {
            if (us.getType() == SkillType.OFFERED) {
                offeredByUser.computeIfAbsent(us.getUserId(), k -> new ArrayList<>()).add(us);
                offeredBySkillId.computeIfAbsent(us.getSkill().getId(), k -> new ArrayList<>()).add(us);
            } else {
                wantedByUser.computeIfAbsent(us.getUserId(), k -> new ArrayList<>()).add(us);
                wantedBySkillId.computeIfAbsent(us.getSkill().getId(), k -> new ArrayList<>()).add(us);
            }
        }

        List<UserSkill> myOffered = offeredByUser.getOrDefault(currentUserId, List.of());
        List<UserSkill> myWanted = wantedByUser.getOrDefault(currentUserId, List.of());

        if (myOffered.isEmpty() || myWanted.isEmpty()) {
            return new SwapMatchingResponse(currentUserId, 0, 0, List.of(), List.of());
        }

        // Index des compétences recherchées par A : skillId -> UserSkill WANTED de A
        Map<Long, UserSkill> myWantedBySkillId = new HashMap<>();
        for (UserSkill w : myWanted) {
            myWantedBySkillId.put(w.getSkill().getId(), w);
        }

        List<SwapCircleResponse> directMatches = new ArrayList<>();
        List<SwapCircleResponse> triangularCircles = new ArrayList<>();
        Set<String> seenDirectKeys = new HashSet<>();
        Set<String> seenTriangleKeys = new HashSet<>();

        // 1. Parcourir les compétences que A peut enseigner (A -> B)
        for (UserSkill aOffers : myOffered) {
            List<UserSkill> potentialBs = wantedBySkillId.getOrDefault(aOffers.getSkill().getId(), List.of());

            for (UserSkill bWants : potentialBs) {
                String userB = bWants.getUserId();
                if (userB.equals(currentUserId)) {
                    continue;
                }

                List<UserSkill> bOfferedList = offeredByUser.getOrDefault(userB, List.of());

                // --- Cas A : Match Direct Mutuel (2-way : A <-> B) ---
                for (UserSkill bOffers : bOfferedList) {
                    UserSkill aWants = myWantedBySkillId.get(bOffers.getSkill().getId());
                    if (aWants != null) {
                        String key = userB + "|" + aOffers.getSkill().getId() + "|" + bOffers.getSkill().getId();
                        if (seenDirectKeys.add(key)) {
                            SwapHopResponse hop1 = toHop(aOffers, bWants, endorsementCounts);
                            SwapHopResponse hop2 = toHop(bOffers, aWants, endorsementCounts);
                            int score = computeCircleScore(List.of(hop1, hop2), endorsementCounts, List.of(aOffers, bOffers));
                            String summary = currentUserId + " enseigne " + aOffers.getSkill().getName() + " à " + userB
                                + " ↔ " + userB + " enseigne " + bOffers.getSkill().getName() + " à " + currentUserId;
                            directMatches.add(new SwapCircleResponse(
                                "DIRECT_2_WAY",
                                score,
                                summary,
                                List.of(hop1, hop2)
                            ));
                        }
                    }

                    // --- Cas B : Cercle Triangulaire (3-way : A -> B -> C -> A) ---
                    List<UserSkill> potentialCs = wantedBySkillId.getOrDefault(bOffers.getSkill().getId(), List.of());
                    for (UserSkill cWants : potentialCs) {
                        String userC = cWants.getUserId();
                        if (userC.equals(currentUserId) || userC.equals(userB)) {
                            continue;
                        }

                        List<UserSkill> cOfferedList = offeredByUser.getOrDefault(userC, List.of());
                        for (UserSkill cOffers : cOfferedList) {
                            UserSkill aWantsFromC = myWantedBySkillId.get(cOffers.getSkill().getId());
                            if (aWantsFromC != null) {
                                String triKey = userB + ">" + userC + "|"
                                    + aOffers.getSkill().getId() + "|"
                                    + bOffers.getSkill().getId() + "|"
                                    + cOffers.getSkill().getId();
                                if (seenTriangleKeys.add(triKey)) {
                                    SwapHopResponse hop1 = toHop(aOffers, bWants, endorsementCounts);
                                    SwapHopResponse hop2 = toHop(bOffers, cWants, endorsementCounts);
                                    SwapHopResponse hop3 = toHop(cOffers, aWantsFromC, endorsementCounts);
                                    int score = computeCircleScore(
                                        List.of(hop1, hop2, hop3),
                                        endorsementCounts,
                                        List.of(aOffers, bOffers, cOffers)
                                    );
                                    String summary = currentUserId + " enseigne " + aOffers.getSkill().getName() + " à " + userB
                                        + " → " + userB + " enseigne " + bOffers.getSkill().getName() + " à " + userC
                                        + " → " + userC + " enseigne " + cOffers.getSkill().getName() + " à " + currentUserId;
                                    triangularCircles.add(new SwapCircleResponse(
                                        "TRIANGULAR_3_WAY",
                                        score,
                                        summary,
                                        List.of(hop1, hop2, hop3)
                                    ));
                                }
                            }
                        }
                    }
                }
            }
        }

        directMatches.sort(Comparator.comparingInt(SwapCircleResponse::compatibilityScore).reversed());
        triangularCircles.sort(Comparator.comparingInt(SwapCircleResponse::compatibilityScore).reversed());

        List<SwapCircleResponse> limitedDirect = directMatches.stream().limit(limit).toList();
        List<SwapCircleResponse> limitedTriangular = triangularCircles.stream().limit(limit).toList();

        return new SwapMatchingResponse(
            currentUserId,
            limitedDirect.size(),
            limitedTriangular.size(),
            limitedDirect,
            limitedTriangular
        );
    }

    private SwapHopResponse toHop(UserSkill mentorOffer,
                                  UserSkill learnerWant,
                                  Map<Long, Long> endorsementCounts) {
        long count = endorsementCounts.getOrDefault(mentorOffer.getId(), 0L);
        return new SwapHopResponse(
            mentorOffer.getUserId(),
            learnerWant.getUserId(),
            mentorOffer.getId(),
            mentorOffer.getSkill().getId(),
            mentorOffer.getSkill().getName(),
            mentorOffer.getSkill().getCategory().getName(),
            mentorOffer.getLevel(),
            learnerWant.getLevel(),
            MentorBadge.fromEndorsementCount(count)
        );
    }

    /**
     * Calcule un score de compatibilité sur 100 :
     * - Base 60 pts
     * - Alignement pédagogique des niveaux (mentor >= apprenant : +25 pts max)
     * - Fiabilité des mentors via endorsements (+15 pts max)
     */
    private int computeCircleScore(List<SwapHopResponse> hops,
                                   Map<Long, Long> endorsementCounts,
                                   List<UserSkill> mentorOffers) {
        double levelScoreSum = 0.0;
        for (SwapHopResponse hop : hops) {
            int mentorRank = levelRank(hop.mentorLevel());
            int learnerRank = levelRank(hop.learnerTargetLevel());
            if (mentorRank > learnerRank) {
                levelScoreSum += 25.0;
            } else if (mentorRank == learnerRank) {
                levelScoreSum += 18.0;
            } else {
                levelScoreSum += 8.0;
            }
        }
        double avgLevelScore = levelScoreSum / hops.size();

        double trustScoreSum = 0.0;
        for (UserSkill offer : mentorOffers) {
            long endorsements = endorsementCounts.getOrDefault(offer.getId(), 0L);
            trustScoreSum += Math.min(15.0, endorsements * 3.0);
        }
        double avgTrustScore = trustScoreSum / mentorOffers.size();

        return (int) Math.min(100, Math.round(60.0 + avgLevelScore + avgTrustScore));
    }

    private int levelRank(SkillLevel level) {
        if (level == null) {
            return 1;
        }
        return switch (level) {
            case EXPERT -> 3;
            case INTERMEDIATE -> 2;
            case BEGINNER -> 1;
        };
    }
}
