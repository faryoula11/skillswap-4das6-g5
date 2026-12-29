package tn.esprit.skillswap.learning.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tn.esprit.skillswap.learning.event.LearningEvent;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Publication RabbitMQ sans serveur : le RabbitTemplate est simule. */
class RabbitEventPublisherTest {

    private final LearningEvent event = LearningEvent.of("certificate.issued",
            Map.of("certificateCode", "LRN-2026-ABCDEF", "learnerId", "u1", "skillId", 3L));

    @Test
    void sendsAFlatJsonBodyOnTheSkillswapExchangeWithTheEventRoutingKey() {
        RabbitTemplate template = mock(RabbitTemplate.class);
        new RabbitEventPublisher(template).publish(event);

        verify(template).convertAndSend(eq("skillswap.events"), eq("certificate.issued"),
                eq(RabbitEventPublisher.body(event)));
        Map<String, Object> body = RabbitEventPublisher.body(event);
        assertThat(body).containsEntry("eventId", event.eventId())
                .containsEntry("certificateCode", "LRN-2026-ABCDEF")
                .containsEntry("skillId", 3L)
                .containsKey("occurredAt");
    }

    @Test
    void aBrokerFailureDoesNotBreakTheUserOperation() {
        RabbitTemplate template = mock(RabbitTemplate.class);
        doThrow(new AmqpException("connection refused"))
                .when(template).convertAndSend(anyString(), anyString(), any(Object.class));

        assertThatCode(() -> new RabbitEventPublisher(template).publish(event)).doesNotThrowAnyException();
    }
}
