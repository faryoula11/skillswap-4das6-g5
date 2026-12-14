package tn.esprit.skillswap.learning.dto;

import tn.esprit.skillswap.learning.model.CertificateStatus;

import java.time.Instant;

/** Verification publique d'un certificat par son code (sans l'identifiant de l'apprenant). */
public record CertificateVerification(
        String code,
        boolean valid,
        CertificateStatus status,
        Long skillId,
        String skillName,
        int score,
        String badgeCode,
        Instant issuedAt,
        Instant revokedAt
) {
}
