package com.skillswap.forumservice.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Publie les événements du forum sur RabbitMQ (asynchrone).
 * L'envoi a lieu APRÈS la validation de la transaction : on n'annonce jamais
 * un sujet ou une réponse qui n'a finalement pas été enregistré.
 * Si RabbitMQ est indisponible, l'action de l'utilisateur réussit quand même
 * et l'erreur est journalisée.
 */
@Component
public class ForumEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(ForumEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;

    public ForumEventPublisher(RabbitTemplate rabbitTemplate, @Value("${app.rabbit.exchange}") String exchange) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
    }

    public void publish(String routingKey, String type, Map<String, Object> payload) {
        EventEnvelope event = new EventEnvelope(UUID.randomUUID().toString(), type, Instant.now(), payload);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(routingKey, event);
                }
            });
        } else {
            send(routingKey, event);
        }
    }

    private void send(String routingKey, EventEnvelope event) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, event);
            log.info("Événement publié {} ({})", routingKey, event.eventId());
        } catch (AmqpException e) {
            log.error("Impossible de publier {} : {}", routingKey, e.getMessage());
        }
    }
}
