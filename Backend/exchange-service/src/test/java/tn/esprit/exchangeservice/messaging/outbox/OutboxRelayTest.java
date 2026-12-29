package tn.esprit.exchangeservice.messaging.outbox;

import org.junit.jupiter.api.Test;
import tn.esprit.exchangeservice.client.SkillClient;
import tn.esprit.exchangeservice.dto.SkillDetailsResponse;
import tn.esprit.exchangeservice.messaging.ExchangeEventPublisher;
import tn.esprit.exchangeservice.messaging.RabbitTopology;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class OutboxRelayTest {

    private static final String COMPLETED = """
            {"eventId":"exchange-completed-7","exchangeId":7,"requesterId":"learner","receiverId":"teacher",\
            "learnerId":"learner","teacherId":"teacher","skillId":3,"skillName":null,"occurredAt":"2026-12-21T10:00:00Z"}""";
    private static final String CANCELLED = "{\"eventId\":\"exchange-cancelled-8\",\"exchangeId\":8}";

    private final OutboxRepository repository = mock(OutboxRepository.class);
    private final ExchangeEventPublisher publisher = mock(ExchangeEventPublisher.class);
    private final SkillClient skillClient = mock(SkillClient.class);
    private final RabbitTopology topology = mock(RabbitTopology.class);
    private final OutboxRelay relay = relay(true);

    private OutboxRelay relay(boolean enabled) {
        return new OutboxRelay(repository, publisher, topology, skillClient, JsonMapper.builder().build(),
                enabled, 2, Duration.ofSeconds(30), Duration.ofDays(30));
    }

    private static OutboxRepository.PendingEvent event(long id, String routingKey, String payload, int attempts) {
        String eventId = routingKey.equals(ExchangeOutbox.EXCHANGE_COMPLETED) ? "exchange-completed-7" : "exchange-cancelled-8";
        return new OutboxRepository.PendingEvent(id, eventId, routingKey, "text/plain", payload, attempts);
    }

    private void claims(List<OutboxRepository.PendingEvent> events) {
        when(repository.claim(anyInt(), any(), anyString())).thenReturn(events, List.of());
    }

    @Test
    void marksAnEventPublishedOnlyAfterConfirmation() {
        claims(List.of(event(1, ExchangeOutbox.EXCHANGE_CANCELLED, CANCELLED, 0)));
        when(publisher.publish(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(repository.markPublished(eq(1L), anyString())).thenReturn(true);

        assertEquals(1, relay.publishPending());
        verify(publisher).publish("exchange-cancelled-8", "exchange.cancelled", "text/plain", CANCELLED);
        verify(repository, never()).markForRetry(anyLong(), any(), any(), any());
    }

    @Test
    void keepsAFailedEventPendingWithGrowingDelays() {
        claims(List.of(event(1, ExchangeOutbox.EXCHANGE_CANCELLED, CANCELLED, 3)));
        when(publisher.publish(any(), any(), any(), any())).thenReturn(Optional.of("non routé : NO_ROUTE"));

        assertEquals(0, relay.publishPending());
        verify(repository).markForRetry(eq(1L), anyString(), eq(Duration.ofSeconds(40)), eq("non routé : NO_ROUTE"));
        verify(repository, never()).markPublished(anyLong(), any());

        assertEquals(List.of(5L, 10L, 20L, 40L, 80L, 160L, 320L, 600L, 600L),
                List.of(1, 2, 3, 4, 5, 6, 7, 8, 30).stream().map(n -> OutboxRelay.retryDelay(n).toSeconds()).toList());
        assertEquals(600, OutboxRelay.retryDelay(Integer.MAX_VALUE).toSeconds());
    }

    @Test
    void addsTheSkillNameBeforeTheFirstAttemptOnly() {
        claims(List.of(event(1, ExchangeOutbox.EXCHANGE_COMPLETED, COMPLETED, 0)));
        when(skillClient.getSkillById(3L)).thenReturn(new SkillDetailsResponse(3L, "Cuisine"));
        when(publisher.publish(any(), any(), any(), any())).thenReturn(Optional.empty());

        relay.publishPending();
        String expected = COMPLETED.replace("\"skillName\":null", "\"skillName\":\"Cuisine\"");
        verify(repository).updatePayload(eq(1L), anyString(), eq(expected));
        verify(publisher).publish(eq("exchange-completed-7"), eq("exchange.completed"), any(), eq(expected));

        // Un nouvel essai renvoie le message enregistré, sans relire skill-service
        claims(List.of(event(1, ExchangeOutbox.EXCHANGE_COMPLETED, COMPLETED, 1)));
        relay.publishPending();
        verify(skillClient, times(1)).getSkillById(3L);
    }

    @Test
    void publishesWithoutSkillNameIfSkillServiceFails() {
        claims(List.of(event(1, ExchangeOutbox.EXCHANGE_COMPLETED, COMPLETED, 0)));
        when(skillClient.getSkillById(3L)).thenThrow(new IllegalStateException("skill-service arrêté"));
        when(publisher.publish(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(repository.markPublished(eq(1L), anyString())).thenReturn(true);

        assertEquals(1, relay.publishPending());
        verify(publisher).publish(any(), any(), any(), eq(COMPLETED));
        verify(repository, never()).updatePayload(anyLong(), any(), any());
    }

    @Test
    void readsBatchesUntilNothingIsLeftAndIgnoresALostLease() {
        when(repository.claim(eq(2), any(), anyString())).thenReturn(
                List.of(event(1, "exchange.cancelled", CANCELLED, 0), event(2, "exchange.cancelled", CANCELLED, 0)),
                List.of(event(3, "exchange.cancelled", CANCELLED, 0)));
        when(publisher.publish(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(repository.markPublished(anyLong(), anyString())).thenReturn(true, false, true);

        assertEquals(2, relay.publishPending());
        verify(repository, times(2)).claim(anyInt(), any(), anyString());
    }

    @Test
    void anEventWhoseQueuesCannotBeDeclaredIsNotPublishedAndTheTopologyIsCheckedAgainLater() {
        when(repository.claim(anyInt(), any(), anyString())).thenReturn(
                List.of(event(1, "exchange.cancelled", CANCELLED, 0), event(2, "exchange.cancelled", CANCELLED, 0)),
                List.of(), List.of(event(1, "exchange.cancelled", CANCELLED, 1)), List.of());
        when(topology.ensure("exchange.cancelled"))
                .thenReturn(Optional.of("topologie RabbitMQ refusée : PRECONDITION_FAILED"), Optional.empty());
        when(publisher.publish(any(), any(), any(), any())).thenReturn(Optional.empty());
        when(repository.markPublished(anyLong(), anyString())).thenReturn(true);

        assertEquals(0, relay.publishPending());
        verify(repository).markForRetry(eq(1L), anyString(), eq(Duration.ofSeconds(5)), contains("PRECONDITION_FAILED"));
        verify(repository).markForRetry(eq(2L), anyString(), eq(Duration.ofSeconds(5)), contains("PRECONDITION_FAILED"));
        verifyNoInteractions(publisher);
        verify(topology, times(1)).ensure("exchange.cancelled");

        // Nouvel essai : la topologie est revérifiée avant de publier
        assertEquals(1, relay.publishPending());
        verify(topology, times(2)).ensure("exchange.cancelled");
        verify(publisher).publish(any(), eq("exchange.cancelled"), any(), any());
    }

    @Test
    void aDisabledRelayDoesNothingAndADatabaseFailureIsSurvived() {
        relay(false).poll();
        relay(false).wakeUp();
        relay(false).purge();
        verifyNoInteractions(repository, publisher, topology);

        when(repository.claim(anyInt(), any(), anyString())).thenThrow(new IllegalStateException("base arrêtée"));
        relay.poll();
        verifyNoInteractions(publisher);
    }
}
