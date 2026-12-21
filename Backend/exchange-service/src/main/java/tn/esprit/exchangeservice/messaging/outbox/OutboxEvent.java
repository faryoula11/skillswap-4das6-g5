package tn.esprit.exchangeservice.messaging.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * Événement RabbitMQ enregistré dans la transaction métier, puis publié par OutboxRelay.
 * Décrit la table outbox_events (voir sql/V003) ; elle est lue et écrite par OutboxRepository.
 */
@Entity
@Table(
        name = "outbox_events",
        uniqueConstraints = @UniqueConstraint(name = "uk_outbox_event_id", columnNames = "event_id"),
        indexes = @Index(name = "idx_outbox_pending", columnList = "status, next_attempt_at")
)
public class OutboxEvent {

    public static final String PENDING = "PENDING";
    public static final String PUBLISHED = "PUBLISHED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** eventId du message : un même événement ne peut être enregistré qu'une fois. */
    @Column(name = "event_id", nullable = false)
    private String eventId;

    /** Numéro de l'échange concerné. */
    @Column(name = "aggregate_id")
    private Long aggregateId;

    @Column(name = "routing_key", nullable = false, length = 100)
    private String routingKey;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "payload", nullable = false, columnDefinition = "text")
    private String payload;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    /** Réservation par un relais : expirée, la ligne peut être reprise. */
    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "lease_token", length = 36)
    private String leaseToken;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxEvent() {
    }
}
