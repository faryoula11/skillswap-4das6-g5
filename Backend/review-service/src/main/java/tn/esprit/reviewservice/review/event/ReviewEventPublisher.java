package tn.esprit.reviewservice.review.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tn.esprit.reviewservice.common.config.RabbitConfig;
import tn.esprit.reviewservice.review.entity.Review;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReviewEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    // eventType : "review.created" ou "review.deleted" (sert aussi de routing key)
    public void publish(String eventType, Review review, Long skillId) {
        ReviewEvent event = new ReviewEvent(
                UUID.randomUUID().toString(), eventType,
                review.getId(), review.getExchangeId(),
                review.getReviewerId(), review.getReviewedId(),
                skillId, review.getRating(), Instant.now());
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EVENTS_EXCHANGE, eventType, event);
            log.info("Événement publié : {}", event);
        } catch (AmqpException e) {
            // L'avis reste enregistré même si RabbitMQ est arrêté
            log.error("RabbitMQ indisponible, événement non publié : {}", event, e);
        }
    }
}