package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tn.esprit.skillswap.learning.model.CertificateStatus;

import java.time.Instant;

/** Verification publique d'un certificat par son code (sans l'identifiant de l'apprenant). */
public record CertificateVerification(
        @Schema(description = "Code public du certificat", example = "LRN-2026-A7K9QX")
        String code,
        @Schema(description = "Certificat encore valide ?", example = "true")
        boolean valid,
        @Schema(description = "Etat du certificat", example = "VALID")
        CertificateStatus status,
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,
        @Schema(description = "Nom de la competence", example = "Java")
        String skillName,
        @Schema(description = "Score obtenu, en %", example = "100")
        int score,
        @Schema(description = "Badge obtenu", example = "GOLD")
        String badgeCode,
        @Schema(description = "Date de delivrance", example = "2026-12-20T10:35:00Z")
        Instant issuedAt,
        @Schema(description = "Date de revocation, null si valide")
        Instant revokedAt
) {
}
