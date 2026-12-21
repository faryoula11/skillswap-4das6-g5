package tn.esprit.exchangeservice.messaging.outbox;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;
import tn.esprit.exchangeservice.messaging.RabbitTopology;

import java.util.Map;
import java.util.TreeMap;

/**
 * /actuator/health : événements en attente et erreurs de topologie RabbitMQ.
 * DOWN si les files des consommateurs ne peuvent pas être vérifiées : les opérations métier continuent,
 * mais les événements concernés restent dans PostgreSQL jusqu'à correction.
 */
@Component("outbox")
public class OutboxHealthIndicator implements HealthIndicator {

    private static final long LATE_AFTER_SECONDS = 600;

    private final OutboxRepository repository;
    private final RabbitTopology topology;

    public OutboxHealthIndicator(OutboxRepository repository, RabbitTopology topology) {
        this.repository = repository;
        this.topology = topology;
    }

    @Override
    public Health health() {
        Map<String, Object> backlog = repository.backlog();
        long oldest = ((Number) backlog.get("oldest_seconds")).longValue();
        Map<String, RabbitTopology.Failure> failures = topology.failures();

        Health.Builder health = failures.isEmpty() ? Health.up() : Health.down();
        health.withDetail("pending", backlog.get("pending"))
                .withDetail("oldestPendingSeconds", oldest)
                .withDetail("late", oldest > LATE_AFTER_SECONDS);
        if (!failures.isEmpty()) {
            Map<String, String> errors = new TreeMap<>();
            failures.forEach((routingKey, failure) -> errors.put(routingKey, failure.error() + " (" + failure.at() + ")"));
            health.withDetail("topologyErrors", errors);
        }
        return health.build();
    }
}
