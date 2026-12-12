package com.skillswap.credit.dto;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public record AdjustmentRequest(@NotBlank String userId,
                                @NotNull @DecimalMin("0.01") @Digits(integer=8, fraction=2) BigDecimal amount,
                                @NotBlank String eventId, String description) {}
