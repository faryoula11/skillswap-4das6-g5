package tn.esprit.skillswap.learning.dto;

import java.time.Instant;

public record AttemptSummary(Long id, Long quizId, Long skillId, int score, boolean passed, Instant takenAt) {
}
