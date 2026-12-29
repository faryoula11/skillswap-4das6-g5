package com.skillswap.credit.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ExchangeCancelledEvent(
        String eventId,
        Long exchangeId,
        String reason,
        Instant occurredAt
) {}
