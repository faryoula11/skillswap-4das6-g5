package com.skillswap.forumservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de PUT /api/forum/topics/{id} (la compétence ne change pas). */
public record TopicUpdateRequest(
        @NotBlank @Size(min = 5, max = 150) String title,
        @NotBlank @Size(min = 10, max = 5000) String content) {
}
