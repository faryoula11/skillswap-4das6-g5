package tn.esprit.exchangeservice.messaging.outbox;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tn.esprit.exchangeservice.client.SkillClient;
import tn.esprit.exchangeservice.dto.SkillDetailsResponse;
import tn.esprit.exchangeservice.messaging.ExchangeCompletedEvent;
import tn.esprit.exchangeservice.messaging.ExchangeEventPublisher;
import tn.esprit.exchangeservice.messaging.RabbitTopology;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Publie les événements en attente. Livraison « au moins une fois » : un message peut être reçu deux fois
 * (confirmation perdue) ; les consommateurs l'ignorent grâce à son eventId.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    static final Duration FIRST_RETRY = Duration.ofSeconds(5);
    static final Duration MAX_RETRY = Duration.ofMinutes(10);

    private final OutboxRepository repository;
    private final ExchangeEventPublisher publisher;
    private final RabbitTopology topology;
    private final SkillClient skillClient;
    private final JsonMapper jsonMapper;
    private final boolean enabled;
    private final int batchSize;
    private final Duration lease;
    private final Duration retention;

    /** Un seul passage à la fois dans cette instance ; les autres instances sont tenues à l'écart par SKIP LOCKED. */
    private final ReentrantLock running = new ReentrantLock();
    /** Réveil après un commit : au plus un passage en attente, les suivants sont inutiles. */
    private final ThreadPoolExecutor wakeUps = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1),
            runnable -> {
                Thread thread = new Thread(runnable, "outbox-relay");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.DiscardPolicy());

    public OutboxRelay(
            OutboxRepository repository,
            ExchangeEventPublisher publisher,
            RabbitTopology topology,
            SkillClient skillClient,
            JsonMapper jsonMapper,
            @Value("${exchange.outbox.relay.enabled:true}") boolean enabled,
            @Value("${exchange.outbox.batch-size:20}") int batchSize,
            @Value("${exchange.outbox.lease:30s}") Duration lease,
            @Value("${exchange.outbox.retention:30d}") Duration retention) {

        this.repository = repository;
        this.publisher = publisher;
        this.topology = topology;
        this.skillClient = skillClient;
        this.jsonMapper = jsonMapper;
        this.enabled = enabled;
        this.batchSize = batchSize;
        this.lease = lease;
        this.retention = retention;
    }

    @Scheduled(fixedDelayString = "${exchange.outbox.poll-interval:2s}")
    public void poll() {
        if (enabled) {
            publishPendingSafely();
        }
    }

    public void wakeUp() {
        if (enabled) {
            wakeUps.execute(this::publishPendingSafely);
        }
    }

    /** Publie tout ce qui est prêt ; rend le nombre d'événements confirmés. */
    public int publishPending() {
        if (!running.tryLock()) {
            return 0;
        }
        try {
            int published = 0;
            List<OutboxRepository.PendingEvent> batch;
            do {
                String token = UUID.randomUUID().toString();
                batch = repository.claim(batchSize, lease, token);
                // Topologie revérifiée à chaque passage, donc à chaque nouvel essai ; une fois par routing key
                Map<String, Optional<String>> topologyProblems = new HashMap<>();
                for (OutboxRepository.PendingEvent event : batch) {
                    Optional<String> problem = topologyProblems.computeIfAbsent(event.routingKey(), topology::ensure);
                    if (problem.isPresent()) {
                        retryLater(event, token, problem.get());
                    } else if (publish(event, token)) {
                        published++;
                    }
                }
            } while (batch.size() == batchSize);
            return published;
        } finally {
            running.unlock();
        }
    }

    private void publishPendingSafely() {
        try {
            publishPending();
        } catch (RuntimeException e) {
            // Base indisponible : nouvel essai au prochain passage
            log.warn("Relais outbox interrompu : {}", e.getMessage());
        }
    }

    private boolean publish(OutboxRepository.PendingEvent event, String token) {
        String payload = withSkillName(event, token);
        Optional<String> failure = publisher.publish(
                event.eventId(), event.routingKey(), event.contentType(), payload);

        if (failure.isEmpty()) {
            return repository.markPublished(event.id(), token);
        }
        retryLater(event, token, failure.get());
        return false;
    }

    /** L'événement reste dans PostgreSQL : rien n'est perdu ni bloqué côté métier. */
    private void retryLater(OutboxRepository.PendingEvent event, String token, String error) {
        Duration delay = retryDelay(event.attempts() + 1);
        repository.markForRetry(event.id(), token, delay, error);
        log.warn("Événement {} non publié (tentative {}), nouvel essai dans {} s : {}",
                event.eventId(), event.attempts() + 1, delay.toSeconds(), error);
    }

    /** 5 s, 10 s, 20 s… jusqu'à 10 minutes ; sans limite de tentatives, pour ne perdre aucun événement. */
    static Duration retryDelay(int attempt) {
        long seconds = FIRST_RETRY.toSeconds() << Math.min(attempt - 1, 20);
        return seconds >= MAX_RETRY.toSeconds() ? MAX_RETRY : Duration.ofSeconds(seconds);
    }

    /**
     * Le nom de la compétence n'est plus lu pendant la transaction métier : il est ajouté avant le premier envoi,
     * puis enregistré pour que chaque nouvel essai envoie le même message. Inconnu, il reste null, comme avant.
     */
    private String withSkillName(OutboxRepository.PendingEvent event, String token) {
        if (event.attempts() > 0 || !ExchangeOutbox.EXCHANGE_COMPLETED.equals(event.routingKey())) {
            return event.payload();
        }
        ExchangeCompletedEvent completed = jsonMapper.readValue(event.payload(), ExchangeCompletedEvent.class);
        if (completed.skillName() != null || completed.skillId() == null) {
            return event.payload();
        }
        String skillName = skillName(completed.skillId());
        if (skillName == null) {
            return event.payload();
        }
        String payload = jsonMapper.writeValueAsString(new ExchangeCompletedEvent(
                completed.eventId(), completed.exchangeId(), completed.requesterId(), completed.receiverId(),
                completed.learnerId(), completed.teacherId(), completed.skillId(), skillName, completed.occurredAt()));
        repository.updatePayload(event.id(), token, payload);
        return payload;
    }

    private String skillName(Long skillId) {
        try {
            SkillDetailsResponse skill = skillClient.getSkillById(skillId);
            return skill != null ? skill.name() : null;
        } catch (RuntimeException e) {
            log.warn("Nom de la compétence {} indisponible : {}", skillId, e.getClass().getSimpleName());
            return null;
        }
    }

    @Scheduled(cron = "${exchange.outbox.purge-cron:0 30 3 * * *}")
    public void purge() {
        if (enabled) {
            int deleted = repository.purgePublished(retention);
            if (deleted > 0) {
                log.info("Outbox : {} événements publiés supprimés", deleted);
            }
        }
    }

    @PreDestroy
    void stop() {
        wakeUps.shutdownNow();
    }
}
