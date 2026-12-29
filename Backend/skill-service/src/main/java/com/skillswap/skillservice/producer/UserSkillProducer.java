package com.skillswap.skillservice.producer;

import com.skillswap.skillservice.config.RabbitMQConfig;
import com.skillswap.skillservice.dto.UserSkillEvent;
import com.skillswap.skillservice.model.UserSkill;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/**
 * Producteur RabbitMQ de skill-service.
 * Publie les événements userskill.created et userskill.deleted sur l'exchange skillswap.events.
 */
@Service
public class UserSkillProducer {

    private static final Logger log = LoggerFactory.getLogger(UserSkillProducer.class);

    private final RabbitTemplate rabbitTemplate;

    public UserSkillProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishUserSkillCreated(UserSkill userSkill) {
        UserSkillEvent event = UserSkillEvent.created(
                userSkill.getId(),
                userSkill.getUserId(),
                userSkill.getSkill().getId(),
                userSkill.getSkill().getName(),
                userSkill.getType(),
                userSkill.getLevel()
        );
        send(RabbitMQConfig.ROUTING_KEY_CREATED, event);
    }

    public void publishUserSkillDeleted(UserSkill userSkill) {
        UserSkillEvent event = UserSkillEvent.deleted(
                userSkill.getId(),
                userSkill.getUserId(),
                userSkill.getSkill().getId(),
                userSkill.getSkill().getName(),
                userSkill.getType(),
                userSkill.getLevel()
        );
        send(RabbitMQConfig.ROUTING_KEY_DELETED, event);
    }

    private void send(String routingKey, UserSkillEvent event) {
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.EVENTS_EXCHANGE, routingKey, event);
            log.info("Événement RabbitMQ publié [{} -> {}] : userSkillId={}, skill={}, userId={}",
                    RabbitMQConfig.EVENTS_EXCHANGE, routingKey,
                    event.userSkillId(), event.skillName(), event.userId());
        } catch (Exception ex) {
            log.warn("Impossible de publier l'événement RabbitMQ [{}] (broker indisponible) : {}",
                    routingKey, ex.getMessage());
        }
    }
}
