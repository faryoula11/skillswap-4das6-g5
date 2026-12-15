package com.skillswap.credit.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserDeletedEvent(
        String eventId,
        String userId,
        String keycloakId,
        Instant occurredAt
) {
    public String resolvedUserId() {
        return (keycloakId != null && !keycloakId.isBlank()) ? keycloakId : userId;
    }
}
