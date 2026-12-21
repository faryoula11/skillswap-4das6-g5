package tn.esprit.skillswap.learning.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Ce que learning-service lit dans la reponse de exchange-service (GET /api/exchanges/{id}).
 * Les autres champs (dates...) sont ignores : on ne depend que de ce qui sert a la regle.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ExchangeView(
        Long id,
        String status,
        String requesterKeycloakId,
        Long skillId) {

    static final String COMPLETED = "COMPLETED";

    /**
     * L'echange est termine, porte sur cette competence et l'utilisateur (sub Keycloak) en est l'apprenant :
     * c'est lui qui l'a demande (requester). Le formateur (receiver) ne peut pas certifier ce qu'il a enseigne.
     */
    public boolean isCompletedWith(String learnerId, Long expectedSkillId) {
        return COMPLETED.equals(status)
                && skillId != null && skillId.equals(expectedSkillId)
                && learnerId != null
                && learnerId.equals(requesterKeycloakId);
    }
}
