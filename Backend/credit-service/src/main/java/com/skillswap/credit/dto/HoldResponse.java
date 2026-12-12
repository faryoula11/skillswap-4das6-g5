package com.skillswap.credit.dto;
import com.skillswap.credit.enums.HoldStatus;
import java.math.BigDecimal;
public record HoldResponse(Long exchangeId, String learnerUserId, String providerUserId,
                           BigDecimal amount, HoldStatus status) {}
