package tn.esprit.exchangeservice.dto;

import tn.esprit.exchangeservice.Entities.Participant;

public record PartnerResponse(
        String keycloakId,
        String firstName,
        String lastName
) {

    public static PartnerResponse of(Participant participant) {
        return new PartnerResponse(
                participant.getKeycloakId(),
                participant.getFirstName(),
                participant.getLastName()
        );
    }
}
