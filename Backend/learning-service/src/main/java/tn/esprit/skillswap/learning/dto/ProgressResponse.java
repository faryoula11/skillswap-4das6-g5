package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tn.esprit.skillswap.learning.model.ProgressStatus;

import java.time.Instant;

public record ProgressResponse(
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,
        @Schema(description = "Meilleur score, en %", example = "100")
        int bestScore,
        @Schema(description = "Nombre de tentatives", example = "1")
        int attemptsCount,
        @Schema(description = "Etat de la competence", example = "VALIDATED")
        ProgressStatus status,
        @Schema(description = "Date de validation, null si en cours", example = "2026-12-20T10:30:00Z")
        Instant validatedAt
) {
}
