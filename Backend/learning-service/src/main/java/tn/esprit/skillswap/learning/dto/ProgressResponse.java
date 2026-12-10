package tn.esprit.skillswap.learning.dto;

import tn.esprit.skillswap.learning.model.ProgressStatus;

import java.time.Instant;

public record ProgressResponse(
        Long skillId,
        int bestScore,
        int attemptsCount,
        ProgressStatus status,
        Instant validatedAt
) {
}
