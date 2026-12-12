package com.skillswap.credit.dto;
import com.skillswap.credit.enums.WalletStatus;
import java.math.BigDecimal;
public record WalletResponse(Long id, String userId, BigDecimal balance, BigDecimal totalEarned,
                             BigDecimal totalSpent, WalletStatus status) {}
