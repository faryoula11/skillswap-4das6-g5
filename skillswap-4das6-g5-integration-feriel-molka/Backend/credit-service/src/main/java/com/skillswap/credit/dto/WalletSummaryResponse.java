package com.skillswap.credit.dto;

import com.skillswap.credit.enums.WalletStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record WalletSummaryResponse(
        Long id,
        String userId,
        BigDecimal availableBalance,
        BigDecimal heldBalance,
        BigDecimal totalBalance,
        BigDecimal totalEarned,
        BigDecimal totalSpent,
        WalletStatus status,
        boolean lowBalance,
        BigDecimal lowBalanceThreshold,
        long activeHoldsCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
