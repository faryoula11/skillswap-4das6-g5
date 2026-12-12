package com.skillswap.credit.dto;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public record HoldRequest(@NotNull @Positive Long exchangeId,
                          @NotBlank String learnerUserId, @NotBlank String providerUserId,
                          @NotNull @DecimalMin("0.01") @Digits(integer=8, fraction=2) BigDecimal amount,
                          @NotBlank String eventId) {}
