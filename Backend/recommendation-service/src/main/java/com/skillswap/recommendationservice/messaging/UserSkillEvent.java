package com.skillswap.recommendationservice.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

/**
 * Contrat JSON exact des événements publiés par skill-service (userskill.created / userskill.deleted).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSkillEvent(
    String eventId,
    String eventType,
    Long userSkillId,
    String userId,
    Long skillId,
    String skillName,
    String type,
    String level,
    Instant occurredAt
) {
}
