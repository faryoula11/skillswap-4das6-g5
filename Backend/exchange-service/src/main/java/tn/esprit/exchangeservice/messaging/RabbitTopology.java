package tn.esprit.exchangeservice.messaging;

import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Files des consommateurs d'exchange-service, déclarées avant chaque publication pour qu'aucun message ne se perde
 * quand un consommateur n'a encore jamais démarré.
 *
 * COUPLAGE : ces définitions recopient à l'identique celles de credit-service (config/RabbitConfig.java) et de
 * recommendation-service (app/rabbitmq.py). Si l'un d'eux change ses files, mettre ce fichier à jour.
 * Une déclaration identique ne modifie rien ; une déclaration différente est refusée par RabbitMQ sans rien changer,
 * et l'événement concerné reste alors dans l'outbox. Rien n'est jamais supprimé ni vidé.
 */
@Component
public class RabbitTopology {

    private static final Logger log = LoggerFactory.getLogger(RabbitTopology.class);

    // credit-service : config/RabbitConfig.java
    public static final String CREDIT_QUEUE = "credit-service.queue";
    public static final String CREDIT_DLX = "credit-service.dlx";
    public static final String CREDIT_DLQ = "credit-service.dlq";
    public static final String CREDIT_DLQ_ROUTING_KEY = "credit-service.dead";

    // recommendation-service : app/rabbitmq.py
    public static final String RECOMMENDATION_QUEUE = "recommendation.exchange.queue";

    private enum Consumer { CREDIT, RECOMMENDATION }

    /** Consommateurs de chaque événement publié par exchange-service. */
    private static final Map<String, List<Consumer>> CONSUMERS = Map.of(
            "exchange.completed", List.of(Consumer.CREDIT, Consumer.RECOMMENDATION),
            "exchange.cancelled", List.of(Consumer.CREDIT)
    );

    /** Dernier échec par routing key ; vidé dès qu'une vérification réussit. */
    public record Failure(String error, Instant at) {}

    private final RabbitTemplate rabbitTemplate;
    private final Map<String, Failure> failures = new ConcurrentHashMap<>();

    public RabbitTopology(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /** Déclare ce dont l'événement a besoin ; rend vide si tout est en place, sinon la raison. */
    public Optional<String> ensure(String routingKey) {
        try {
            rabbitTemplate.execute(channel -> {
                declare(channel, routingKey);
                return null;
            });
            failures.remove(routingKey);
            return Optional.empty();

        } catch (AmqpConnectException e) {
            return failed(routingKey, "RabbitMQ indisponible : " + rootMessage(e));
        } catch (AmqpException e) {
            return failed(routingKey, "topologie RabbitMQ refusée : " + rootMessage(e));
        }
    }

    public Map<String, Failure> failures() {
        return Map.copyOf(failures);
    }

    private Optional<String> failed(String routingKey, String error) {
        Failure previous = failures.put(routingKey, new Failure(error, Instant.now()));
        if (previous == null || !previous.error().equals(error)) {
            log.warn("Événements {} non publiés : {}", routingKey, error);
        }
        return Optional.of(error);
    }

    private static void declare(Channel channel, String routingKey) throws IOException {
        // Mêmes propriétés que les autres services : topic, durable
        channel.exchangeDeclare(ExchangeEventPublisher.EXCHANGE, "topic", true, false, null);

        for (Consumer consumer : CONSUMERS.getOrDefault(routingKey, List.of())) {
            switch (consumer) {
                case CREDIT -> {
                    channel.exchangeDeclare(CREDIT_DLX, "direct", true, false, null);
                    channel.queueDeclare(CREDIT_DLQ, true, false, false, null);
                    channel.queueBind(CREDIT_DLQ, CREDIT_DLX, CREDIT_DLQ_ROUTING_KEY);
                    channel.queueDeclare(CREDIT_QUEUE, true, false, false, Map.of(
                            "x-dead-letter-exchange", CREDIT_DLX,
                            "x-dead-letter-routing-key", CREDIT_DLQ_ROUTING_KEY));
                }
                case RECOMMENDATION -> channel.queueDeclare(RECOMMENDATION_QUEUE, true, false, false, null);
            }
            channel.queueBind(consumer == Consumer.CREDIT ? CREDIT_QUEUE : RECOMMENDATION_QUEUE,
                    ExchangeEventPublisher.EXCHANGE, routingKey);
        }
    }

    private static String rootMessage(Throwable error) {
        String message = error.getMessage();
        for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null) {
                message = cause.getMessage();
            }
        }
        return message;
    }
}
