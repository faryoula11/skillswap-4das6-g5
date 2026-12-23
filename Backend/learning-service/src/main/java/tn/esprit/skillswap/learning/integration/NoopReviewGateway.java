package tn.esprit.skillswap.learning.integration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Mode autonome (learning.review.verify=false) : on considere que l'avis a ete laisse. */
@Component
@ConditionalOnProperty(name = "learning.review.verify", havingValue = "false", matchIfMissing = true)
public class NoopReviewGateway implements ReviewGateway {

    @Override
    public boolean hasReviewed(Long exchangeId, String learnerId) {
        return true;
    }
}
