package com.skillswap.forumservice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Corps de PUT /api/forum/answers/{id}/vote : +1 (utile) ou -1 (pas utile). */
public record VoteRequest(@NotNull @Min(-1) @Max(1) Integer value) {
}
