package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record AttemptSummary(
        @Schema(description = "Identifiant", example = "1")
        Long id,
        @Schema(description = "Quiz", example = "1")
        Long quizId,
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,
        @Schema(description = "Score obtenu, en %", example = "100")
        int score,
        @Schema(description = "Quiz reussi ?", example = "true")
        boolean passed,
        @Schema(description = "Date de la tentative", example = "2026-12-20T10:30:00Z")
        Instant takenAt
) {
}
