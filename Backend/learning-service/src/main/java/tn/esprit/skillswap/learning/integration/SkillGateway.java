package tn.esprit.skillswap.learning.integration;

/**
 * Appel synchrone sortant vers skill-service : "cette competence existe-t-elle dans le catalogue ?".
 * Port (interface) : FeignSkillGateway (OpenFeign + Resilience4j) ou NoopSkillGateway selon learning.skill.verify.
 */
public interface SkillGateway {

    boolean exists(Long skillId);

    /** Nom de la competence, affiche sur le certificat. */
    String name(Long skillId);
}
