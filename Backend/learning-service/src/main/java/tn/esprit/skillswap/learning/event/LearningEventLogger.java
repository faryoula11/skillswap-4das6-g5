package tn.esprit.skillswap.learning.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Etape 1 : les evenements sont simplement affiches dans les logs, APRES le commit de la transaction
 * (on ne publie jamais un evenement pour une donnee qui n'a finalement pas ete enregistree).
 * Avec learning.rabbitmq.enabled=true, RabbitEventPublisher envoie en plus chaque evenement sur RabbitMQ.
 */
@Component
public class LearningEventLogger {

    private static final Logger log = LoggerFactory.getLogger(LearningEventLogger.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEvent(LearningEvent event) {
        log.info("EVENT {} id={} payload={}", event.routingKey(), event.eventId(), event.payload());
    }
}
