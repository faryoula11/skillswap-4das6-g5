package tn.esprit.skillswap.learning.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

/**
 * Regles des tentatives, lues dans le Config Server.
 * RefreshScope : apres POST /actuator/refresh, ce bean est recree avec les nouvelles valeurs,
 * sans redemarrer le service.
 */
@Component
@RefreshScope
public class AttemptRules {

    private final int maxPerQuiz;

    public AttemptRules(@Value("${learning.attempts.max-per-quiz:3}") int maxPerQuiz) {
        this.maxPerQuiz = maxPerQuiz;
    }

    public int maxPerQuiz() {
        return maxPerQuiz;
    }
}
