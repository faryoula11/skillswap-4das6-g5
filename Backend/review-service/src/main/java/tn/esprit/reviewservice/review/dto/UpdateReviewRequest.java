package tn.esprit.reviewservice.review.dto;

import jakarta.validation.constraints.*;

public record UpdateReviewRequest(
        @Min(1) @Max(5) int rating,
        @Size(max = 1000) String comment) {}