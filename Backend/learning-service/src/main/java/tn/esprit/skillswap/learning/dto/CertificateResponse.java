package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tn.esprit.skillswap.learning.model.CertificateStatus;

import java.time.Instant;

public record CertificateResponse(
        @Schema(description = "Identifiant", example = "1")
        Long id,
        @Schema(description = "Code public du certificat", example = "LRN-2026-A7K9QX")
        String code,
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,
        @Schema(description = "Nom de la competence", example = "Java")
        String skillName,
        @Schema(description = "Tentative reussie a l'origine du certificat", example = "1")
        Long attemptId,
        @Schema(description = "Echange a l'origine du certificat", example = "1")
        Long exchangeId,
        @Schema(description = "Score obtenu, en %", example = "100")
        int score,
        @Schema(description = "Badge obtenu", example = "GOLD")
        String badgeCode,
        @Schema(description = "Etat du certificat", example = "VALID")
        CertificateStatus status,
        @Schema(description = "Date de delivrance", example = "2026-12-20T10:35:00Z")
        Instant issuedAt,
        @Schema(description = "Date de revocation, null si valide")
        Instant revokedAt,
        @Schema(description = "Motif de revocation, null si valide")
        String revocationReason
) {
}
