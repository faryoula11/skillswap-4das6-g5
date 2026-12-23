package tn.esprit.skillswap.learning.messaging;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tn.esprit.skillswap.learning.event.LearningEvent;

/**
 * Envoie chaque LearningEvent sur RabbitMQ, APRES le commit (jamais d'evenement pour une donnee non enregistree).
 * routing key = event.routingKey() (assessment.passed, badge.awarded, certificate.issued, certificate.revoked).
 * Corps JSON a plat : eventId, occurredAt, puis les champs du payload.
 */
@Component
@ConditionalOnProperty(name = "learning.rabbitmq.enabled", havingValue = "true")
public class RabbitEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public RabbitEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(LearningEvent event) {
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.EVENTS_EXCHANGE, event.routingKey(), body(event));
        } catch (AmqpException ex) {
            // La donnee est deja enregistree : on journalise l'echec sans annuler l'operation de l'utilisateur.
            log.error("Echec d'envoi RabbitMQ {} id={} : {}", event.routingKey(), event.eventId(), ex.getMessage());
        }
    }

    static Map<String, Object> body(LearningEvent event) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("eventId", event.eventId());
        body.put("occurredAt", event.occurredAt().toString());
        body.putAll(event.payload());
        return body;
    }
}
