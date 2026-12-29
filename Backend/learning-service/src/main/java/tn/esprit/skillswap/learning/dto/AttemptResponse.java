package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/** Resultat d'une tentative : score, reussite, validation de la competence, badge eventuel. */
public record AttemptResponse(
        @Schema(description = "Tentative", example = "1")
        Long attemptId,
        @Schema(description = "Quiz", example = "1")
        Long quizId,
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,
        @Schema(description = "Score obtenu, en %", example = "100")
        int score,
        @Schema(description = "Quiz reussi ?", example = "true")
        boolean passed,
        @Schema(description = "Score minimum pour reussir, en %", example = "70")
        int passingScore,
        @Schema(description = "Nombre de bonnes reponses", example = "5")
        int correctAnswers,
        @Schema(description = "Nombre de questions", example = "5")
        int totalQuestions,
        @Schema(description = "Competence validee ?", example = "true")
        boolean skillValidated,
        BadgeResponse badge,
        List<QuestionResult> results,
        @Schema(description = "Date de la tentative", example = "2026-12-20T10:30:00Z")
        Instant takenAt
) {

    /** Dit seulement si la reponse etait juste, sans reveler la bonne reponse. */
    public record QuestionResult(
            @Schema(description = "Question concernee", example = "1")
            Long questionId,
            @Schema(description = "Bonne reponse ?", example = "true")
            boolean correct
    ) {
    }
}
