package com.skillswap.credit.dto;

import java.math.BigDecimal;

public record BalanceCheckResponse(
        String userId,
        BigDecimal requiredAmount,
        BigDecimal availableBalance,
        boolean sufficient,
        boolean walletActive
) {}
