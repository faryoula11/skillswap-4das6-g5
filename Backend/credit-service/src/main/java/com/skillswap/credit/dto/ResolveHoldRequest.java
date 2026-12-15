package com.skillswap.credit.dto;
import jakarta.validation.constraints.NotBlank;
public record ResolveHoldRequest(@NotBlank String eventId) {}
