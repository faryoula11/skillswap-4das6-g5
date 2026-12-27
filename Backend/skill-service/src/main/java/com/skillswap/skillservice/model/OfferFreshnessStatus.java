package com.skillswap.skillservice.model;

/**
 * Statut de fraîcheur d'une compétence OFFERED active d'un membre.
 */
public enum OfferFreshnessStatus {
    FRESH("À jour"),
    AGING("Bientôt à vérifier"),
    STALE("Inactive — à actualiser ou archiver");

    private final String label;

    OfferFreshnessStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
