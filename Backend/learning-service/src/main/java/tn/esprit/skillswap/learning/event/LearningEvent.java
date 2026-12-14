package tn.esprit.skillswap.learning.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Evenement metier a publier vers les autres services.
 * routingKey : assessment.passed, badge.awarded, certificate.issued, certificate.revoked (exchange "skillswap.events").
 * eventId : permet aux consommateurs d'etre idempotents.
 */
public record LearningEvent(String eventId, String routingKey, Instant occurredAt, Map<String, Object> payload) {

    public static LearningEvent of(String routingKey, Map<String, Object> payload) {
        return new LearningEvent(UUID.randomUUID().toString(), routingKey, Instant.now(), payload);
    }
}
