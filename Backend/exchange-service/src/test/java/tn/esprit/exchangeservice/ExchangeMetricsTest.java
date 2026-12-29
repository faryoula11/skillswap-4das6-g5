package tn.esprit.exchangeservice;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import tn.esprit.exchangeservice.Services.ExchangeService;
import tn.esprit.exchangeservice.config.ExchangeMetrics;
import tn.esprit.exchangeservice.messaging.outbox.OutboxRepository;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExchangeMetricsTest {
    @Test
    void gaugesReflectDatabaseAndDoNotReportStaleCountsAfterFailure() {
        var service = mock(ExchangeService.class);
        var outbox = mock(OutboxRepository.class);
        var registry = new SimpleMeterRegistry();
        try {
            var metrics = new ExchangeMetrics(registry, service, outbox);
            var completed = registry.get("skillswap.exchanges").tag("status", "COMPLETED").gauge();
            var pending = registry.get("skillswap.outbox.pending").gauge();
            assertTrue(Double.isNaN(completed.value()));
            when(service.getGlobalStatistics()).thenReturn(Map.of(ExchangeStatus.COMPLETED, 4L));
            when(outbox.backlog()).thenReturn(Map.of("pending", 2L));
            metrics.refresh();
            assertEquals(4.0, completed.value());
            assertEquals(2.0, pending.value());
            when(service.getGlobalStatistics()).thenThrow(new IllegalStateException());
            assertThrows(IllegalStateException.class, metrics::refresh);
            assertTrue(Double.isNaN(completed.value()));
            assertTrue(Double.isNaN(pending.value()));
        } finally {
            registry.close();
        }
    }
}
