package tn.esprit.skillswap.learning.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BadgeRequest(
        @NotBlank(message = "Le code est obligatoire")
        @Pattern(regexp = "^[A-Z0-9_]{2,30}$", message = "Le code doit etre en majuscules (ex : GOLD)")
        String code,

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 80, message = "Le nom ne doit pas depasser 80 caracteres")
        String name,

        @Size(max = 300, message = "La description ne doit pas depasser 300 caracteres")
        String description,

        @Min(value = 1, message = "Le score minimum doit etre compris entre 1 et 100")
        @Max(value = 100, message = "Le score minimum doit etre compris entre 1 et 100")
        int minScore
) {
}
