package com.skillswap.forumservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/forum/topics. exchangeId est optionnel (sujet lié à un échange). */
public record TopicRequest(
        @NotBlank @Size(min = 5, max = 150) String title,
        @NotBlank @Size(min = 10, max = 5000) String content,
        @NotNull @Positive Long skillId,
        @Positive Long exchangeId) {
}
