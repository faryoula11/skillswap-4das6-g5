package tn.esprit.exchangeservice.messaging;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Envoie un message vers skillswap.events et attend sa confirmation par RabbitMQ.
 * Appelé uniquement par OutboxRelay : les services métier passent par ExchangeOutbox.
 */
@Component
public class ExchangeEventPublisher {

    public static final String EXCHANGE = "skillswap.events";

    private final RabbitTemplate rabbitTemplate;
    private final Duration confirmTimeout;

    public ExchangeEventPublisher(
            RabbitTemplate rabbitTemplate,
            @Value("${exchange.outbox.confirm-timeout:5s}") Duration confirmTimeout) {

        this.rabbitTemplate = rabbitTemplate;
        this.confirmTimeout = confirmTimeout;
    }

    /**
     * Rend vide si RabbitMQ a accepté et routé le message, sinon la raison de l'échec.
     * Exige spring.rabbitmq.publisher-confirm-type=correlated, publisher-returns=true et template.mandatory=true.
     */
    public Optional<String> publish(String eventId, String routingKey, String contentType, String payload) {

        Message message = MessageBuilder
                .withBody(payload.getBytes(StandardCharsets.UTF_8))
                .setContentType(contentType)
                .setContentEncoding("UTF-8")
                .setMessageId(eventId)
                .build();
        CorrelationData correlation = new CorrelationData(eventId);

        try {
            rabbitTemplate.send(EXCHANGE, routingKey, message, correlation);
            CorrelationData.Confirm confirm = correlation.getFuture()
                    .get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);

            if (!confirm.ack()) {
                return Optional.of("refusé par RabbitMQ : " + confirm.reason());
            }
            // Message accepté mais lié à aucune file : il serait perdu
            ReturnedMessage returned = correlation.getReturned();
            if (returned != null) {
                return Optional.of("non routé : " + returned.getReplyText());
            }
            return Optional.empty();

        } catch (TimeoutException e) {
            return Optional.of("confirmation non reçue en " + confirmTimeout.toSeconds() + " s");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.of("publication interrompue");
        } catch (ExecutionException | AmqpException e) {
            return Optional.of("RabbitMQ indisponible : " + e.getMessage());
        }
    }
}
