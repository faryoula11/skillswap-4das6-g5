package com.skillswap.credit.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Règles métier du portefeuille, lues dans le Config Server (config/credit-service.yml).
 * <p>
 * {@code @RefreshScope} : après un {@code POST /actuator/refresh} (rôle ADMIN ou credit_admin),
 * ce bean est recréé avec les nouvelles valeurs, sans redémarrer credit-service.
 * Exemple : passer le bonus de bienvenue de 3 à 5 crédits pendant une campagne d'inscription.
 */
@Component
@RefreshScope
public class CreditRules {

    private final BigDecimal welcomeBonus;
    private final BigDecimal lowBalanceThreshold;
    private final String welcomeMessage;
    private final long holdExpiryHours;

    public CreditRules(
            @Value("${credit.welcome-bonus:3.00}") BigDecimal welcomeBonus,
            @Value("${credit.low-balance-threshold:1.00}") BigDecimal lowBalanceThreshold,
            @Value("${credit.welcome-message:Welcome to SkillSwap Credit Service}") String welcomeMessage,
            @Value("${credit.hold-expiry-hours:168}") long holdExpiryHours
    ) {
        this.welcomeBonus = welcomeBonus;
        this.lowBalanceThreshold = lowBalanceThreshold;
        this.welcomeMessage = welcomeMessage;
        this.holdExpiryHours = holdExpiryHours;
    }

    /** Crédits offerts à la création d'un portefeuille. */
    public BigDecimal welcomeBonus() {
        return welcomeBonus;
    }

    /** En dessous (ou égal), le portefeuille est signalé « solde faible ». */
    public BigDecimal lowBalanceThreshold() {
        return lowBalanceThreshold;
    }

    public String welcomeMessage() {
        return welcomeMessage;
    }

    /** Durée maximale d'une réservation (escrow) avant remboursement automatique de l'apprenant. */
    public long holdExpiryHours() {
        return holdExpiryHours;
    }
}
