package tn.esprit.skillswap.learning.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Set;

public record AttemptRequest(
        /** Echange termine a l'origine du test (facultatif en mode autonome). */
        Long exchangeId,

        @NotEmpty(message = "Au moins une reponse est obligatoire")
        List<@Valid AnswerRequest> answers
) {

    public record AnswerRequest(
            @NotNull(message = "La question est obligatoire")
            Long questionId,

            @NotNull(message = "La liste des options choisies est obligatoire (peut etre vide)")
            Set<Long> selectedOptionIds
    ) {
    }
}
