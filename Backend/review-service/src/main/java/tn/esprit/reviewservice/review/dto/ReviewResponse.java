package tn.esprit.reviewservice.review.dto;

import java.time.LocalDateTime;

public record ReviewResponse(
        Long id, Long exchangeId, String reviewerId, String reviewedId,
        int rating, String comment, LocalDateTime createdAt, LocalDateTime updatedAt) {}