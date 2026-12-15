package com.skillswap.credit.dto;

import java.math.BigDecimal;

public record CreditStatsResponse(
        long totalWallets,
        long activeWallets,
        long frozenWallets,
        long closedWallets,
        BigDecimal totalCirculatingBalance,
        BigDecimal totalHeldCredits,
        long activeHoldsCount,
        long totalTransactionsCount
) {}
