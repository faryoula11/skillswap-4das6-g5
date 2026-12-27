package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Set;

public record AttemptRequest(
        /** Echange termine a l'origine du test (facultatif en mode autonome). */
        @Schema(description = "Echange termine a l'origine du test, necessaire pour un certificat", example = "1")
        Long exchangeId,

        @NotEmpty(message = "Au moins une reponse est obligatoire")
        List<@Valid AnswerRequest> answers
) {

    public record AnswerRequest(
            @NotNull(message = "La question est obligatoire")
            @Schema(description = "Question concernee", example = "1")
            Long questionId,

            @NotNull(message = "La liste des options choisies est obligatoire (peut etre vide)")
            @Schema(description = "Options choisies", example = "[1]")
            Set<Long> selectedOptionIds
    ) {
    }
}
