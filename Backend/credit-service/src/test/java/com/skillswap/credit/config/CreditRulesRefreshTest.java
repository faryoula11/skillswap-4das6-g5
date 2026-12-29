package com.skillswap.credit.config;

import com.skillswap.credit.controller.CreditInfoController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.cloud.context.scope.refresh.RefreshScope;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le bonus de bienvenue change sans redémarrage, mais seulement après un refresh
 * (comme un POST /actuator/refresh après modification de config/credit-service.yml).
 */
@SpringBootTest
@DirtiesContext
class CreditRulesRefreshTest {

    @MockBean
    private JwtDecoder jwtDecoder;

    @Autowired
    private CreditRules rules;

    @Autowired
    private CreditInfoController infoController;

    @Autowired
    private RefreshScope refreshScope;

    @Autowired
    private ConfigurableApplicationContext context;

    @Test
    void welcomeBonusIsReloadedOnRefresh() {
        assertThat(rules.welcomeBonus()).isEqualByComparingTo("3.00");

        // On change la valeur (comme si on modifiait credit-service.yml dans le Config Server)...
        TestPropertyValues.of("credit.welcome-bonus=5.00", "credit.hold-expiry-hours=24").applyTo(context);
        // ... rien ne change tant qu'on n'a pas demandé de refresh,
        assertThat(rules.welcomeBonus()).isEqualByComparingTo("3.00");

        // ... puis le refresh recrée le bean avec la nouvelle valeur, sans redémarrage.
        refreshScope.refreshAll();
        assertThat(rules.welcomeBonus()).isEqualByComparingTo("5.00");
        assertThat(rules.holdExpiryHours()).isEqualTo(24);
        // et GET /api/credits/welcome affiche la nouvelle valeur
        assertThat((BigDecimal) infoController.welcome().get("welcomeBonus")).isEqualByComparingTo("5.00");
    }
}
