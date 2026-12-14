package tn.esprit.skillswap.learning.dto;

import java.time.Instant;
import java.util.List;

/** Resultat d'une tentative : score, reussite, validation de la competence, badge eventuel. */
public record AttemptResponse(
        Long attemptId,
        Long quizId,
        Long skillId,
        int score,
        boolean passed,
        int passingScore,
        int correctAnswers,
        int totalQuestions,
        boolean skillValidated,
        BadgeResponse badge,
        List<QuestionResult> results,
        Instant takenAt
) {

    /** Dit seulement si la reponse etait juste, sans reveler la bonne reponse. */
    public record QuestionResult(Long questionId, boolean correct) {
    }
}
