package tn.esprit.skillswap.learning.integration;

/**
 * Appel synchrone sortant vers exchange-service : "cet echange est-il termine, l'utilisateur en est-il l'apprenant
 * et porte-t-il sur cette competence ?".
 * Port (interface), deux implementations choisies par learning.exchange.verify :
 * NoopExchangeGateway (false, mode autonome) et FeignExchangeGateway (true, OpenFeign + Resilience4j).
 */
public interface ExchangeGateway {

    boolean isCompletedByLearner(Long exchangeId, String learnerId, Long skillId);
}
