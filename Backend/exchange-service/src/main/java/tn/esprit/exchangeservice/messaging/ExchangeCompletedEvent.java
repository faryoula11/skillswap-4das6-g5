package tn.esprit.exchangeservice.messaging;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;

public record ExchangeCompletedEvent(
        String eventId,
        Long exchangeId,
        String requesterId,
        String receiverId,
        String learnerId,
        String teacherId,
        Long skillId,
        String skillName,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        Instant occurredAt
) {
}