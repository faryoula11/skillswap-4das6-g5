package com.skillswap.credit.dto;

import com.skillswap.credit.enums.TransactionStatus;
import com.skillswap.credit.enums.TransactionType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionResponse(
        Long id,
        Long walletId,
        Long exchangeId,
        TransactionType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        TransactionStatus status,
        String description,
        LocalDateTime createdAt
) {}
