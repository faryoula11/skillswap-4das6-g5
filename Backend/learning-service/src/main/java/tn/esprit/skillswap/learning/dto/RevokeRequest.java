package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RevokeRequest(
        @NotBlank(message = "Le motif est obligatoire")
        @Size(max = 255, message = "Le motif ne doit pas depasser 255 caracteres")
        @Schema(description = "Motif de la revocation", example = "Fraude constatee")
        String reason
) {
}
