package tn.esprit.skillswap.learning.integration;

/**
 * Appel synchrone sortant vers review-service : "l'apprenant a-t-il laisse un avis sur cet echange ?".
 * Regle : pas de certificat sans avis sur la seance.
 * Port (interface) : l'implementation reelle (OpenFeign) sera ajoutee a l'etape d'integration.
 */
public interface ReviewGateway {

    boolean hasReviewed(Long exchangeId, String learnerId);
}
