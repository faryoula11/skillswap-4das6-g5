package tn.esprit.skillswap.learning.integration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Mode autonome (learning.exchange.verify=false) : tout echange est accepte. */
@Component
@ConditionalOnProperty(name = "learning.exchange.verify", havingValue = "false", matchIfMissing = true)
public class NoopExchangeGateway implements ExchangeGateway {

    @Override
    public boolean isCompletedParticipant(Long exchangeId, String learnerId, Long skillId) {
        return true;
    }
}
