package com.skillswap.credit.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserRegisteredEvent(
        String eventId,
        String userId,
        String keycloakId,
        String username,
        String email,
        Instant occurredAt
) {
    public String resolvedUserId() {
        return (keycloakId != null && !keycloakId.isBlank()) ? keycloakId : userId;
    }
}
