package tn.esprit.skillswap.learning.integration;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Implementation reelle de ExchangeGateway (learning.exchange.verify=true) :
 * GET /api/exchanges/{id} sur exchange-service via OpenFeign + Eureka, protege par un circuit breaker Resilience4j.
 *
 * - 403 / 404 de exchange-service : l'apprenant n'est pas participant ou l'echange n'existe pas, reponse "non".
 *   Ce n'est pas une panne, donc ces cas ne comptent pas comme des echecs pour le circuit breaker.
 * - Panne, timeout ou circuit ouvert : fallback "non". On ne delivre jamais un certificat sans verification.
 */
@Component
@ConditionalOnProperty(name = "learning.exchange.verify", havingValue = "true")
public class FeignExchangeGateway implements ExchangeGateway {

    static final String CIRCUIT = "exchange-service";
    private static final Logger log = LoggerFactory.getLogger(FeignExchangeGateway.class);

    private final ExchangeClient client;
    private final CircuitBreakerFactory<?, ?> circuitBreakers;

    public FeignExchangeGateway(ExchangeClient client, CircuitBreakerFactory<?, ?> circuitBreakers) {
        this.client = client;
        this.circuitBreakers = circuitBreakers;
    }


    @Override
    public boolean isCompletedParticipant(Long exchangeId, String learnerId) {

        // Recuperer le JWT avant le changement de thread du Circuit Breaker
        String authorization = currentAuthorization();

        return circuitBreakers.create(CIRCUIT).run(
                () -> fetch(exchangeId, authorization, learnerId),
                error -> {
                    log.error(
                            "Circuit breaker fallback - Exchange ID: {}",
                            exchangeId,
                            error
                    );
                    return false;
                }
        );
    }


    private boolean fetch(Long exchangeId, String authorization, String learnerId) {
        log.info("=== EXCHANGE VERIFICATION ===");
        log.info("Exchange ID: {}", exchangeId);
        log.info("Learner ID: {}", learnerId);
        log.info("Authorization present: {}",
                authorization != null && authorization.startsWith("Bearer "));

        try {
            ExchangeView exchange = client.getById(exchangeId, authorization);

            boolean result = exchange != null
                    && exchange.isCompletedWith(learnerId);

            log.info("Exchange status: {}",
                    exchange != null ? exchange.status() : null);
            log.info("Requester: {}",
                    exchange != null ? exchange.requesterKeycloakId() : null);
            log.info("Receiver: {}",
                    exchange != null ? exchange.receiverKeycloakId() : null);
            log.info("Verification result: {}", result);

            return result;

        } catch (FeignException e) {
            log.error("Exchange-service HTTP error: {}", e.status(), e);

            if (e.status() == 403 || e.status() == 404) {
                return false;
            }

            throw e;
        }
    }

    private static String currentAuthorization() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
        }
        return null;
    }
}
