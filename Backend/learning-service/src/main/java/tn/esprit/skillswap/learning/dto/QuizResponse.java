package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tn.esprit.skillswap.learning.model.QuizStatus;

import java.time.Instant;
import java.util.List;

/** Vue complete (avec les bonnes reponses) : reservee au createur du quiz et a l'ADMIN. */
public record QuizResponse(
        @Schema(description = "Identifiant", example = "1")
        Long id,
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,
        @Schema(description = "Titre du quiz", example = "Bases de Java")
        String title,
        @Schema(description = "Description du quiz", example = "Questions sur la JVM et les collections")
        String description,
        @Schema(description = "Score minimum pour reussir, en %", example = "70")
        int passingScore,
        @Schema(description = "Etat du quiz", example = "PUBLISHED")
        QuizStatus status,
        @Schema(description = "Identifiant Keycloak du createur", example = "3f1c9a52-7d1e-4b0a-9c55-2f6e8d7a1b90")
        String createdBy,
        @Schema(description = "Date de creation", example = "2026-12-20T10:15:30Z")
        Instant createdAt,
        List<QuestionResponse> questions
) {

    public record QuestionResponse(
            @Schema(description = "Identifiant", example = "1")
            Long id,
            @Schema(description = "Enonce", example = "Que signifie JVM ?")
            String content,
            @Schema(description = "Points de la question (1 a 10)", example = "1")
            int points,
            List<OptionResponse> options
    ) {
    }

    public record OptionResponse(
            @Schema(description = "Identifiant", example = "1")
            Long id,
            @Schema(description = "Libelle de l'option", example = "Java Virtual Machine")
            String label,
            @Schema(description = "Bonne reponse ?", example = "true")
            boolean correct
    ) {
    }
}
