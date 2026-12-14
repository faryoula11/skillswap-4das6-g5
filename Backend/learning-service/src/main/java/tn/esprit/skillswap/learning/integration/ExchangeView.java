package tn.esprit.skillswap.learning.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Ce que learning-service lit dans la reponse de exchange-service (GET /api/exchanges/{id}).
 * Les autres champs (dates, skillId...) sont ignores : on ne depend que de ce qui sert a la regle.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ExchangeView(
        Long id,
        String status,
        String requesterKeycloakId,
        String receiverKeycloakId) {

    static final String COMPLETED = "COMPLETED";

    /** L'echange est termine et l'apprenant (sub Keycloak) en est l'un des deux participants. */
    public boolean isCompletedWith(String learnerId) {
        return COMPLETED.equals(status)
                && learnerId != null
                && (learnerId.equals(requesterKeycloakId) || learnerId.equals(receiverKeycloakId));
    }
}
