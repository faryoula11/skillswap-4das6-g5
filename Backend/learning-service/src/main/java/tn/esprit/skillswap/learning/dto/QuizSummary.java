package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tn.esprit.skillswap.learning.model.QuizStatus;

public record QuizSummary(
        @Schema(description = "Identifiant", example = "1")
        Long id,
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,
        @Schema(description = "Titre du quiz", example = "Bases de Java")
        String title,
        @Schema(description = "Etat du quiz", example = "PUBLISHED")
        QuizStatus status,
        @Schema(description = "Score minimum pour reussir, en %", example = "70")
        int passingScore,
        @Schema(description = "Nombre de questions", example = "5")
        int questionCount
) {
}
