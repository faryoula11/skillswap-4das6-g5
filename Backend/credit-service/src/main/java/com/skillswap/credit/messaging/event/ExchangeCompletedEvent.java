package com.skillswap.credit.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ExchangeCompletedEvent(
        String eventId,
        Long exchangeId,
        String requesterId,
        String receiverId,
        Instant occurredAt
) {}
