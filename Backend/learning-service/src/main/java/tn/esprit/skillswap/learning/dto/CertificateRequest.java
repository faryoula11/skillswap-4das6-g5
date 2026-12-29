package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Demande de certificat a partir d'une tentative reussie (liee a un echange). */
public record CertificateRequest(
        @NotNull(message = "La tentative est obligatoire")
        @Schema(description = "Tentative reussie, liee a un echange", example = "1")
        Long attemptId
) {
}
