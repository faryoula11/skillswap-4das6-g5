package com.skillswap.credit.dto;

import com.skillswap.credit.enums.HoldStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record HoldResponse(
        Long id,
        Long exchangeId,
        String learnerUserId,
        String providerUserId,
        BigDecimal amount,
        HoldStatus status,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt
) {}
