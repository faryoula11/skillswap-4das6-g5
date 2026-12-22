package tn.esprit.exchangeservice.messaging.outbox;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Accès SQL à outbox_events. Les dates viennent de PostgreSQL (now()) : une seule horloge pour toutes les instances. */
@Repository
public class OutboxRepository {

    /** Ligne réservée par un relais. */
    public record PendingEvent(
            long id,
            String eventId,
            String routingKey,
            String contentType,
            String payload,
            int attempts
    ) {}

    private final NamedParameterJdbcTemplate jdbc;

    public OutboxRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Dans la transaction en cours ; un eventId déjà enregistré est ignoré. Rend vrai si la ligne est créée. */
    public boolean insert(String eventId, Long aggregateId, String routingKey, String contentType, String payload) {
        return jdbc.update("""
                INSERT INTO outbox_events (event_id, aggregate_id, routing_key, content_type, payload,
                                           status, attempts, next_attempt_at, created_at)
                VALUES (:eventId, :aggregateId, :routingKey, :contentType, :payload, 'PENDING', 0, now(), now())
                ON CONFLICT (event_id) DO NOTHING
                """, new MapSqlParameterSource()
                .addValue("eventId", eventId)
                .addValue("aggregateId", aggregateId)
                .addValue("routingKey", routingKey)
                .addValue("contentType", contentType)
                .addValue("payload", payload)) == 1;
    }

    /**
     * Réserve des événements à publier, en une seule requête : SKIP LOCKED empêche deux relais
     * de prendre la même ligne, et une réservation expirée (relais arrêté) rend la ligne disponible.
     */
    public List<PendingEvent> claim(int batchSize, Duration lease, String token) {
        return jdbc.query("""
                UPDATE outbox_events
                SET lease_token = :token, locked_until = now() + make_interval(secs => :lease)
                WHERE id IN (
                    SELECT id FROM outbox_events
                    WHERE status = 'PENDING'
                      AND next_attempt_at <= now()
                      AND (locked_until IS NULL OR locked_until < now())
                    ORDER BY id
                    LIMIT :batch
                    FOR UPDATE SKIP LOCKED
                )
                RETURNING id, event_id, routing_key, content_type, payload, attempts
                """, new MapSqlParameterSource()
                        .addValue("token", token)
                        .addValue("lease", lease.toSeconds())
                        .addValue("batch", batchSize),
                (row, index) -> new PendingEvent(
                        row.getLong("id"),
                        row.getString("event_id"),
                        row.getString("routing_key"),
                        row.getString("content_type"),
                        row.getString("payload"),
                        row.getInt("attempts")
                ))
                .stream()
                .sorted(Comparator.comparingLong(PendingEvent::id))
                .toList();
    }

    /** Les écritures suivantes n'aboutissent que si la réservation appartient encore à ce relais. */
    public boolean updatePayload(long id, String token, String payload) {
        return jdbc.update("""
                UPDATE outbox_events SET payload = :payload WHERE id = :id AND lease_token = :token
                """, Map.of("id", id, "token", token, "payload", payload)) == 1;
    }

    public boolean markPublished(long id, String token) {
        return jdbc.update("""
                UPDATE outbox_events
                SET status = 'PUBLISHED', published_at = now(), attempts = attempts + 1,
                    last_error = NULL, lease_token = NULL, locked_until = NULL
                WHERE id = :id AND lease_token = :token
                """, Map.of("id", id, "token", token)) == 1;
    }

    public boolean markForRetry(long id, String token, Duration delay, String error) {
        return jdbc.update("""
                UPDATE outbox_events
                SET attempts = attempts + 1, next_attempt_at = now() + make_interval(secs => :delay),
                    last_error = :error, lease_token = NULL, locked_until = NULL
                WHERE id = :id AND lease_token = :token
                """, new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("token", token)
                .addValue("delay", delay.toSeconds())
                .addValue("error", error.length() > 500 ? error.substring(0, 500) : error)) == 1;
    }

    public int purgePublished(Duration retention) {
        return jdbc.update("""
                DELETE FROM outbox_events
                WHERE status = 'PUBLISHED' AND published_at < now() - make_interval(secs => :retention)
                """, Map.of("retention", retention.toSeconds()));
    }

    /** Nombre d'événements en attente et âge du plus ancien, en secondes. */
    public Map<String, Object> backlog() {
        return jdbc.queryForMap("""
                SELECT count(*) AS pending,
                       coalesce(extract(epoch FROM now() - min(created_at)), 0)::bigint AS oldest_seconds
                FROM outbox_events WHERE status = 'PENDING'
                """, Map.of());
    }
}
