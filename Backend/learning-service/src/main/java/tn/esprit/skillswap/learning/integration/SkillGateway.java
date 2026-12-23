package tn.esprit.skillswap.learning.integration;

/**
 * Appel synchrone sortant vers skill-service : "cette competence existe-t-elle dans le catalogue ?".
 * Port (interface) : l'implementation reelle (OpenFeign + Resilience4j) sera ajoutee a l'etape d'integration.
 */
public interface SkillGateway {

    boolean exists(Long skillId);

    /** Nom de la competence, affiche sur le certificat. */
    String name(Long skillId);
}
