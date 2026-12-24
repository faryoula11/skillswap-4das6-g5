package tn.esprit.reviewservice.review.event;

import java.time.Instant;

public record ReviewEvent(
        String eventId, String eventType,
        Long reviewId, Long exchangeId,
        String reviewerId, String reviewedId,
        Long skillId, int rating,
        Instant occurredAt) {}