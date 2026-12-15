package com.skillswap.credit.messaging.event;

import java.math.BigDecimal;
import java.time.Instant;

public record CreditLowBalanceEvent(
        String eventId,
        String userId,
        BigDecimal balance,
        BigDecimal threshold,
        Instant occurredAt
) {}
