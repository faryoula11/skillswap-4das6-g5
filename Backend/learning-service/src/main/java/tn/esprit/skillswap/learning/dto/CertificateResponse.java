package tn.esprit.skillswap.learning.dto;

import tn.esprit.skillswap.learning.model.CertificateStatus;

import java.time.Instant;

public record CertificateResponse(
        Long id,
        String code,
        Long skillId,
        String skillName,
        Long attemptId,
        Long exchangeId,
        int score,
        String badgeCode,
        CertificateStatus status,
        Instant issuedAt,
        Instant revokedAt,
        String revocationReason
) {
}
