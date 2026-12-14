package com.skillswap.forumservice.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import com.skillswap.forumservice.service.ExpertService;

import java.util.Map;

/**
 * 2e communication asynchrone : écoute les messages userskill.created / userskill.deleted
 * publiés par skill-service (UserSkillEvent : eventId, userId, skillId, type, ...).
 * Si le traitement échoue, Spring réessaie 3 fois, puis le message part
 * dans la file morte forum-service.dlq (voir application.yml).
 */
@Component
public class UserSkillEventsListener {

    private static final Logger log = LoggerFactory.getLogger(UserSkillEventsListener.class);

    private final ExpertService expertService;

    public UserSkillEventsListener(ExpertService expertService) {
        this.expertService = expertService;
    }

    @RabbitListener(queues = "${app.rabbit.queue}")
    public void onEvent(@Payload Map<String, Object> message,
                        @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey) {
        if (!RoutingKeys.USERSKILL_CREATED.equals(routingKey) && !RoutingKeys.USERSKILL_DELETED.equals(routingKey)) {
            log.debug("Événement ignoré : {}", routingKey);
            return;
        }
        String eventId = stringOf(message.get("eventId"));
        String userId = stringOf(message.get("userId"));
        Long skillId = longOf(message.get("skillId"));
        String type = stringOf(message.get("type"));
        if (eventId == null || userId == null || skillId == null) {
            throw new IllegalArgumentException("Événement " + routingKey + " incomplet : " + message);
        }
        expertService.handleUserSkillEvent(eventId, routingKey, userId, skillId, type);
    }

    private static String stringOf(Object value) {
        return value == null ? null : value.toString();
    }

    private static Long longOf(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        return value == null ? null : Long.valueOf(value.toString());
    }
}
