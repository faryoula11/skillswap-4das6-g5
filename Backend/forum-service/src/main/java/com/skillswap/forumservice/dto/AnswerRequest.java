package com.skillswap.forumservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/forum/topics/{id}/answers et PUT /api/forum/answers/{id}. */
public record AnswerRequest(@NotBlank @Size(min = 2, max = 5000) String content) {
}
