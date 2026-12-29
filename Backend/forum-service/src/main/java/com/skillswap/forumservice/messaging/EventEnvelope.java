package com.skillswap.forumservice.messaging;

import java.time.Instant;
import java.util.Map;

/**
 * Format commun des événements SkillSwap :
 * { "eventId": "...", "type": "ForumAnswerAccepted", "occurredAt": "...", "payload": { ... } }
 */
public record EventEnvelope(String eventId, String type, Instant occurredAt, Map<String, Object> payload) {
}
