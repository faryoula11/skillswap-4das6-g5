package tn.esprit.skillswap.learning.dto;

import java.time.Instant;

public record UserBadgeResponse(Long id, BadgeResponse badge, Long skillId, Instant awardedAt) {
}
