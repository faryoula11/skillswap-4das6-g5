package tn.esprit.skillswap.learning.dto;

import tn.esprit.skillswap.learning.model.QuizStatus;

public record QuizSummary(
        Long id,
        Long skillId,
        String title,
        QuizStatus status,
        int passingScore,
        int questionCount
) {
}
