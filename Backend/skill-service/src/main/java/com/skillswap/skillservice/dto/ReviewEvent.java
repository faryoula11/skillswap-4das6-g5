package com.skillswap.skillservice.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;

/**
 * Contrat JSON des événements review.created et review.deleted publiés par review-service
 * sur l'exchange partagé skillswap.events.
 * Accepte indifféremment "rating" ou "score" pour une compatibilité maximale.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReviewEvent(
    String eventId,
    String eventType,
    Long reviewId,
    Long exchangeId,
    String reviewerId,
    @JsonAlias("ratedUserId")
    String reviewedId,
    Long skillId,
    @JsonAlias("score")
    int rating,
    Instant occurredAt
) {
}
