package com.skillswap.forumservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Ce que forum-service lit dans la réponse de exchange-service (les autres champs sont ignorés). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ExchangeDto(Long id,
                          Long skillId,
                          String status,
                          String requesterKeycloakId,
                          String receiverKeycloakId) {

    /** Vrai si ce membre (id Keycloak) fait partie de l'échange. */
    public boolean hasParticipant(String userId) {
        return userId != null && (userId.equals(requesterKeycloakId) || userId.equals(receiverKeycloakId));
    }
}
