package tn.esprit.skillswap.learning.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

/** Message publie par skill-service (userskill.created / userskill.deleted). Seuls les champs utiles sont lus. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSkillEvent(
        String eventId,
        String eventType,
        Long userSkillId,
        String userId,
        Long skillId,
        String skillName,
        Instant occurredAt
) {
}
