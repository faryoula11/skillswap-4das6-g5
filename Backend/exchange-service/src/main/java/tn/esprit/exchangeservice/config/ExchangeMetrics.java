package tn.esprit.exchangeservice.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import tn.esprit.exchangeservice.Services.ExchangeService;
import tn.esprit.exchangeservice.messaging.outbox.OutboxRepository;

import java.util.Map;

@Component
public class ExchangeMetrics {
    private final ExchangeService service;
    private final OutboxRepository outbox;
    private volatile Map<ExchangeStatus, Long> counts = Map.of();
    private volatile double pending = Double.NaN;

    public ExchangeMetrics(MeterRegistry registry, ExchangeService service, OutboxRepository outbox) {
        this.service = service;
        this.outbox = outbox;
        for (ExchangeStatus status : ExchangeStatus.values()) {
            Gauge.builder("skillswap.exchanges", this, metrics -> metrics.count(status))
                    .tag("status", status.name()).register(registry);
        }
        Gauge.builder("skillswap.outbox.pending", this, metrics -> metrics.pending)
                .register(registry);
    }

    private double count(ExchangeStatus status) {
        Long value = counts.get(status);
        return value == null ? Double.NaN : value.doubleValue();
    }

    // Keep database reads out of the Prometheus request path.
    @Scheduled(fixedDelayString = "${exchange.metrics.interval:15s}")
    public void refresh() {
        try {
            counts = service.getGlobalStatistics();
            pending = ((Number) outbox.backlog().get("pending")).doubleValue();
        } catch (RuntimeException failure) {
            counts = Map.of();
            pending = Double.NaN;
            throw failure;
        }
    }
}
