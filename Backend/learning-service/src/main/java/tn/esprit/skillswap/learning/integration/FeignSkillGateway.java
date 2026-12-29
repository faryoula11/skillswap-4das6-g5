package tn.esprit.skillswap.learning.integration;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;

/**
 * Implementation reelle de SkillGateway (learning.skill.verify=true) :
 * GET /api/skills/{id} sur skill-service via OpenFeign + Eureka, protege par un circuit breaker Resilience4j.
 *
 * - 404 : la competence n'existe pas, reponse "non". Ce n'est pas une panne.
 * - Panne, timeout ou circuit ouvert : la competence est acceptee avec un nom generique. Une panne du catalogue
 *   ne bloque ni un quiz ni un certificat (contrairement a l'echange, qui est la preuve exigee).
 */
@Component
@ConditionalOnProperty(name = "learning.skill.verify", havingValue = "true")
public class FeignSkillGateway implements SkillGateway {

    static final String CIRCUIT = "skill-service";
    private static final Logger log = LoggerFactory.getLogger(FeignSkillGateway.class);

    private final SkillClient client;
    private final CircuitBreakerFactory<?, ?> circuitBreakers;

    public FeignSkillGateway(SkillClient client, CircuitBreakerFactory<?, ?> circuitBreakers) {
        this.client = client;
        this.circuitBreakers = circuitBreakers;
    }

    @Override
    public boolean exists(Long skillId) {
        return circuitBreakers.create(CIRCUIT).run(() -> fetch(skillId) != null, error -> {
            logFailure(skillId, error);
            return true;
        });
    }

    @Override
    public String name(Long skillId) {
        String generic = "Competence " + skillId;
        return circuitBreakers.create(CIRCUIT).run(() -> {
            SkillClient.SkillView skill = fetch(skillId);
            return skill == null || skill.name() == null ? generic : skill.name();
        }, error -> {
            logFailure(skillId, error);
            return generic;
        });
    }

    private SkillClient.SkillView fetch(Long skillId) {
        try {
            return client.getById(skillId);
        } catch (FeignException.NotFound e) {
            return null;
        }
    }

    private static void logFailure(Long skillId, Throwable error) {
        log.warn("skill-service indisponible pour la competence {} : {}", skillId, error.toString());
    }
}
