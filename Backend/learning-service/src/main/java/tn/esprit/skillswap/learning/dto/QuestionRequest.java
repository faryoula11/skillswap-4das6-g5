package tn.esprit.skillswap.learning.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record QuestionRequest(
        @NotBlank(message = "L'enonce est obligatoire")
        @Size(max = 500, message = "L'enonce ne doit pas depasser 500 caracteres")
        String content,

        @Min(value = 1, message = "Les points doivent etre compris entre 1 et 10")
        @Max(value = 10, message = "Les points doivent etre compris entre 1 et 10")
        Integer points,

        @NotNull(message = "Les options sont obligatoires")
        @Size(min = 2, max = 6, message = "Une question doit avoir entre 2 et 6 options")
        List<@Valid OptionRequest> options
) {

    public record OptionRequest(
            @NotBlank(message = "Le libelle de l'option est obligatoire")
            @Size(max = 300, message = "Le libelle ne doit pas depasser 300 caracteres")
            String label,

            boolean correct
    ) {
    }
}
