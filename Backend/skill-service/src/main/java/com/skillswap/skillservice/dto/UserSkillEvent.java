package com.skillswap.skillservice.dto;

import com.skillswap.skillservice.model.SkillLevel;
import com.skillswap.skillservice.model.SkillType;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié sur RabbitMQ (exchange skillswap.events)
 * lors de la création, réactivation ou suppression logique d'une compétence membre.
 */
public record UserSkillEvent(
    String eventId,
    String eventType,
    Long userSkillId,
    String userId,
    Long skillId,
    String skillName,
    SkillType type,
    SkillLevel level,
    Instant occurredAt
) {
    public static UserSkillEvent created(Long userSkillId, String userId, Long skillId,
                                         String skillName, SkillType type, SkillLevel level) {
        return new UserSkillEvent(
            UUID.randomUUID().toString(),
            "userskill.created",
            userSkillId,
            userId,
            skillId,
            skillName,
            type,
            level,
            Instant.now()
        );
    }

    public static UserSkillEvent deleted(Long userSkillId, String userId, Long skillId,
                                         String skillName, SkillType type, SkillLevel level) {
        return new UserSkillEvent(
            UUID.randomUUID().toString(),
            "userskill.deleted",
            userSkillId,
            userId,
            skillId,
            skillName,
            type,
            level,
            Instant.now()
        );
    }
}
