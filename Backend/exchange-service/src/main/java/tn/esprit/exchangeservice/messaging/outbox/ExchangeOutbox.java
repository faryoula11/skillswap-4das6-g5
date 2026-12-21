package tn.esprit.exchangeservice.messaging.outbox;

import org.springframework.amqp.core.MessageProperties;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tn.esprit.exchangeservice.messaging.ExchangeCompletedEvent;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Enregistre les événements d'échange dans la transaction métier (Transactional Outbox).
 * Exige une transaction : l'événement et le changement de statut sont validés ou annulés ensemble.
 * Contrats inchangés : mêmes routing keys, mêmes champs, mêmes eventId.
 */
@Component
public class ExchangeOutbox {

    public static final String EXCHANGE_COMPLETED = "exchange.completed";
    public static final String EXCHANGE_CANCELLED = "exchange.cancelled";

    private final OutboxRepository repository;
    private final OutboxRelay relay;
    private final JsonMapper jsonMapper;

    public ExchangeOutbox(OutboxRepository repository, OutboxRelay relay, JsonMapper jsonMapper) {
        this.repository = repository;
        this.relay = relay;
        this.jsonMapper = jsonMapper;
    }

    /** Fin d'un échange : credit-service transfère les crédits, recommendation-service met à jour le graphe. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void exchangeCompleted(ExchangeCompletedEvent event) {
        enqueue(event.eventId(), event.exchangeId(), EXCHANGE_COMPLETED,
                MessageProperties.CONTENT_TYPE_JSON, jsonMapper.writeValueAsString(event));
    }

    /** Refus ou annulation : credit-service rembourse une éventuelle réservation. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void exchangeCancelled(Long exchangeId) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", "exchange-cancelled-" + exchangeId);
        event.put("exchangeId", exchangeId);
        // Type de contenu historique de ce message (texte JSON)
        enqueue((String) event.get("eventId"), exchangeId, EXCHANGE_CANCELLED,
                MessageProperties.CONTENT_TYPE_TEXT_PLAIN, jsonMapper.writeValueAsString(event));
    }

    private void enqueue(String eventId, Long exchangeId, String routingKey, String contentType, String payload) {
        if (repository.insert(eventId, exchangeId, routingKey, contentType, payload)) {
            // Publication rapide après le commit ; sinon, le relais planifié la reprend
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    relay.wakeUp();
                }
            });
        }
    }
}
