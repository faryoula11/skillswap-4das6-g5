package com.skillswap.credit.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Active les tâches planifiées (expiration automatique des réservations).
 * Désactivable avec credit.hold-expiry.enabled=false (c'est le cas pendant les tests).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "credit.hold-expiry.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
