package tn.esprit.reviewservice.review.dto;

import jakarta.validation.constraints.*;

public record ReviewRequest(
        @NotNull Long exchangeId,
        @NotBlank String reviewedId,
        @Min(1) @Max(5) int rating,
        @Size(max = 1000) String comment) {}