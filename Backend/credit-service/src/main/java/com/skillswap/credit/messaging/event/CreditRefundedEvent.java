package com.skillswap.credit.messaging.event;

import java.math.BigDecimal;
import java.time.Instant;

public record CreditRefundedEvent(
        String eventId,
        Long exchangeId,
        String userId,
        BigDecimal amount,
        Instant occurredAt
) {}
