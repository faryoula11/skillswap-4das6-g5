package com.skillswap.forumservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

/**
 * Règles du forum lues dans le Config Server (fichier config/forum-service.yml).
 *
 * @RefreshScope : après un POST /actuator/refresh, ce bean est recréé avec les nouvelles valeurs,
 * sans redémarrer forum-service. Exemple : passer la longueur minimale d'une réponse de 10 à 30
 * caractères pour améliorer la qualité des réponses pendant une période d'examens.
 */
@Component
@RefreshScope
public class ForumRules {

    private final int minAnswerLength;

    public ForumRules(@Value("${forum.rules.min-answer-length:10}") int minAnswerLength) {
        this.minAnswerLength = minAnswerLength;
    }

    /** Nombre minimal de caractères d'une réponse (espaces au début et à la fin non comptés). */
    public int minAnswerLength() {
        return minAnswerLength;
    }
}
