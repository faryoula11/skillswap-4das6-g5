package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record UserBadgeResponse(
        @Schema(description = "Identifiant", example = "1")
        Long id,
        BadgeResponse badge,
        @Schema(description = "Competence (id dans skill-service)", example = "10")
        Long skillId,
        @Schema(description = "Date d'obtention", example = "2026-12-20T10:30:00Z")
        Instant awardedAt
) {
}
