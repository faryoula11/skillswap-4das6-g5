package com.skillswap.forumservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import com.skillswap.forumservice.entity.ReportTarget;

/** Corps de POST /api/forum/reports. */
public record ReportRequest(
        @NotNull ReportTarget targetType,
        @NotNull @Positive Long targetId,
        @NotBlank @Size(min = 5, max = 500) String reason) {
}
