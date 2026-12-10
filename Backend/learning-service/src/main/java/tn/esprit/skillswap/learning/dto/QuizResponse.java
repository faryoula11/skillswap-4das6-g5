package tn.esprit.skillswap.learning.dto;

import tn.esprit.skillswap.learning.model.QuizStatus;

import java.time.Instant;
import java.util.List;

/** Vue complete (avec les bonnes reponses) : reservee au createur du quiz et a l'ADMIN. */
public record QuizResponse(
        Long id,
        Long skillId,
        String title,
        String description,
        int passingScore,
        QuizStatus status,
        String createdBy,
        Instant createdAt,
        List<QuestionResponse> questions
) {

    public record QuestionResponse(Long id, String content, int points, List<OptionResponse> options) {
    }

    public record OptionResponse(Long id, String label, boolean correct) {
    }
}
