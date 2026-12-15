package com.skillswap.credit.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** Mémorise les événements RabbitMQ déjà traités : un eventId reçu deux fois est ignoré. */
@Entity
@Table(name = "processed_event")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProcessedEvent {

    @Id
    @Column(name = "event_id", length = 64)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;

    @Column(name = "processed_at", nullable = false)
    private LocalDateTime processedAt;

    @PrePersist void onCreate() { if (processedAt == null) processedAt = LocalDateTime.now(); }
}
