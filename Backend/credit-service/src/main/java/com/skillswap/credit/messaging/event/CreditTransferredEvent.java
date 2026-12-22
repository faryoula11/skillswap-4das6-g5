package com.skillswap.credit.messaging.event;

import java.math.BigDecimal;
import java.time.Instant;

public record CreditTransferredEvent(
        String eventId,
        Long exchangeId,
        String fromUserId,
        String toUserId,
        BigDecimal amount,
        Instant occurredAt
) {}
