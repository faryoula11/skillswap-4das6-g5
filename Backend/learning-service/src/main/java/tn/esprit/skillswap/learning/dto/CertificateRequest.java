package tn.esprit.skillswap.learning.dto;

import jakarta.validation.constraints.NotNull;

/** Demande de certificat a partir d'une tentative reussie (liee a un echange). */
public record CertificateRequest(
        @NotNull(message = "La tentative est obligatoire")
        Long attemptId
) {
}
