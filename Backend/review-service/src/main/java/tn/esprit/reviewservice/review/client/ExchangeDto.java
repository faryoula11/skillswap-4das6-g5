package tn.esprit.reviewservice.review.client;

public record ExchangeDto(
        Long id, String status,
        String requesterKeycloakId, String receiverKeycloakId,
        Long skillId) {}