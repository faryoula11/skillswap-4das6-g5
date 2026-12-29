package com.skillswap.skillservice.model;

/**
 * Badge dynamique attribué à un mentor en fonction du nombre d'endorsements (parrainages)
 * reçus par ses pairs sur une compétence OFFERED.
 */
public enum MentorBadge {

    NOUVEAU("Nouveau Mentor"),
    CONFIRME("Mentor Confirmé"),
    MENTOR_VERIFIE("Mentor Vérifié"),
    TOP_MENTOR("Top Mentor");

    private final String label;

    MentorBadge(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static MentorBadge fromEndorsementCount(long count) {
        if (count >= 5) {
            return TOP_MENTOR;
        }
        if (count >= 3) {
            return MENTOR_VERIFIE;
        }
        if (count >= 1) {
            return CONFIRME;
        }
        return NOUVEAU;
    }
}
