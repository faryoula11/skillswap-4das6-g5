package tn.esprit.exchangeservice.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Résultat d'un envoi selon la réponse de RabbitMQ ; les cas réels sont couverts par OutboxRabbitTest. */
class ExchangeEventPublisherTest {

    private final RabbitTemplate template = mock(RabbitTemplate.class);
    private final ExchangeEventPublisher publisher = new ExchangeEventPublisher(template, Duration.ofMillis(200));

    private Optional<String> publishAnd(java.util.function.Consumer<CorrelationData> broker) {
        doAnswer(invocation -> {
            broker.accept(invocation.getArgument(3));
            return null;
        }).when(template).send(any(), any(), any(Message.class), any(CorrelationData.class));
        return publisher.publish("exchange-cancelled-8", "exchange.cancelled", "text/plain", "{\"exchangeId\":8}");
    }

    @Test
    void sendsTheMessageWithItsEventIdAndWaitsForTheConfirmation() {
        assertEquals(Optional.empty(), publishAnd(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(true, null))));

        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
        verify(template).send(eq("skillswap.events"), eq("exchange.cancelled"), message.capture(), any(CorrelationData.class));
        MessageProperties properties = message.getValue().getMessageProperties();
        assertEquals("{\"exchangeId\":8}", new String(message.getValue().getBody(), StandardCharsets.UTF_8));
        assertEquals("text/plain", properties.getContentType());
        assertEquals("UTF-8", properties.getContentEncoding());
        assertEquals("exchange-cancelled-8", properties.getMessageId());
    }

    @Test
    void reportsRefusedUnroutableUnconfirmedAndUnreachableMessages() {
        assertEquals(Optional.of("refusé par RabbitMQ : disque plein"),
                publishAnd(c -> c.getFuture().complete(new CorrelationData.Confirm(false, "disque plein"))));

        assertTrue(publishAnd(c -> {
            c.setReturned(new ReturnedMessage(new Message(new byte[0]), 312, "NO_ROUTE", "skillswap.events", "exchange.cancelled"));
            c.getFuture().complete(new CorrelationData.Confirm(true, null));
        }).orElseThrow().startsWith("non routé : NO_ROUTE"));

        assertEquals(Optional.of("confirmation non reçue en 0 s"), publishAnd(c -> { }));

        doThrow(new AmqpConnectException(new java.net.ConnectException("Connection refused")))
                .when(template).send(any(), any(), any(Message.class), any(CorrelationData.class));
        assertTrue(publisher.publish("e", "exchange.cancelled", "text/plain", "{}").orElseThrow().startsWith("RabbitMQ indisponible"));
    }
}
