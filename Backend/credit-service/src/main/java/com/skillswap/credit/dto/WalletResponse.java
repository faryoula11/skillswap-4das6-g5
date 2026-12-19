package com.skillswap.credit.dto;

import com.skillswap.credit.enums.WalletStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record WalletResponse(
        Long id,
        String userId,
        BigDecimal balance,
        BigDecimal totalEarned,
        BigDecimal totalSpent,
        WalletStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
