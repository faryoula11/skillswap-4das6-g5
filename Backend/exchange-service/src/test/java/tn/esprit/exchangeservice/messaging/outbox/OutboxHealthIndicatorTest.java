package tn.esprit.exchangeservice.messaging.outbox;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import tn.esprit.exchangeservice.messaging.RabbitTopology;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OutboxHealthIndicatorTest {

    private final OutboxRepository repository = mock(OutboxRepository.class);
    private final RabbitTopology topology = mock(RabbitTopology.class);
    private final OutboxHealthIndicator indicator = new OutboxHealthIndicator(repository, topology);

    @Test
    void reportsPendingEventsAndTopologyErrors() {
        when(repository.backlog()).thenReturn(Map.of("pending", 2L, "oldest_seconds", 700L));
        when(topology.failures()).thenReturn(Map.of());
        Health healthy = indicator.health();
        assertEquals(Status.UP, healthy.getStatus());
        assertEquals(2L, healthy.getDetails().get("pending"));
        assertEquals(true, healthy.getDetails().get("late"));

        when(topology.failures()).thenReturn(Map.of("exchange.completed",
                new RabbitTopology.Failure("topologie RabbitMQ refusée : PRECONDITION_FAILED", Instant.EPOCH)));
        Health broken = indicator.health();
        assertEquals(Status.DOWN, broken.getStatus());
        assertTrue(broken.getDetails().get("topologyErrors").toString().contains("exchange.completed=topologie RabbitMQ refusée"));
    }
}
