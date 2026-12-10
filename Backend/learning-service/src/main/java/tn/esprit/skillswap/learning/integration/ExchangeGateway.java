package tn.esprit.skillswap.learning.integration;

/**
 * Appel synchrone sortant vers exchange-service : "cet echange est-il termine et l'apprenant y participe-t-il ?".
 * Port (interface) : l'implementation reelle (OpenFeign + Resilience4j) sera ajoutee a l'etape d'integration.
 */
public interface ExchangeGateway {

    boolean isCompletedParticipant(Long exchangeId, String learnerId);
}
