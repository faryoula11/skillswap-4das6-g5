package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record QuizRequest(
        @NotNull(message = "La competence est obligatoire")
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,

        @NotBlank(message = "Le titre est obligatoire")
        @Size(min = 3, max = 150, message = "Le titre doit contenir entre 3 et 150 caracteres")
        @Schema(description = "Titre du quiz", example = "Bases de Java")
        String title,

        @Size(max = 1000, message = "La description ne doit pas depasser 1000 caracteres")
        @Schema(description = "Description du quiz", example = "Questions sur la JVM et les collections")
        String description,

        @Min(value = 1, message = "Le seuil doit etre compris entre 1 et 100")
        @Max(value = 100, message = "Le seuil doit etre compris entre 1 et 100")
        @Schema(description = "Score minimum pour reussir, en %", example = "70")
        Integer passingScore
) {
}
