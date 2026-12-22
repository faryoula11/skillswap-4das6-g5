package com.skillswap.forumservice.dto;

import java.util.List;

/**
 * Chiffres du haut de la page Forum (route publique GET /api/forum/stats) :
 * compteurs des pastilles, tuiles par compétence et bandeau "Experts actifs".
 */
public record ForumStatsResponse(
        long totalTopics,
        long unansweredTopics,
        long resolvedTopics,
        List<SkillStat> skills,
        List<ActiveExpert> experts) {

    /** Une tuile : une compétence, son nombre de sujets et de sujets sans meilleure réponse. */
    public record SkillStat(Long skillId, String skillName, long topics, long open) {
    }

    /** Un membre qui aide beaucoup : nombre de réponses, de meilleures réponses, compétences où il répond le plus. */
    public record ActiveExpert(String userId, String name, long answers, long acceptedAnswers, List<String> skills) {
    }
}
