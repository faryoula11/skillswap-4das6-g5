package tn.esprit.skillswap.learning.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record QuizRequest(
        @NotNull(message = "La competence est obligatoire")
        Long skillId,

        @NotBlank(message = "Le titre est obligatoire")
        @Size(min = 3, max = 150, message = "Le titre doit contenir entre 3 et 150 caracteres")
        String title,

        @Size(max = 1000, message = "La description ne doit pas depasser 1000 caracteres")
        String description,

        @Min(value = 1, message = "Le seuil doit etre compris entre 1 et 100")
        @Max(value = 100, message = "Le seuil doit etre compris entre 1 et 100")
        Integer passingScore
) {
}
