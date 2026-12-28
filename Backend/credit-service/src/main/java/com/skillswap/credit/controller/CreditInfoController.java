package com.skillswap.credit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Montre d'où vient la configuration du service (TP Config Server) :
 * avec le Config Server lancé, les valeurs viennent de config/credit-service.yml,
 * sinon de l'application.yml local.
 */
@RestController
@RequestMapping("/api/credits")
@Tag(name = "Configuration", description = "Valeurs lues depuis le Config Server")
public class CreditInfoController {

    private final String welcomeMessage;
    private final BigDecimal welcomeBonus;
    private final BigDecimal lowBalanceThreshold;

    public CreditInfoController(
            @Value("${credit.welcome-message:Welcome to SkillSwap Credit Service}") String welcomeMessage,
            @Value("${credit.welcome-bonus:3.00}") BigDecimal welcomeBonus,
            @Value("${credit.low-balance-threshold:1.00}") BigDecimal lowBalanceThreshold
    ) {
        this.welcomeMessage = welcomeMessage;
        this.welcomeBonus = welcomeBonus;
        this.lowBalanceThreshold = lowBalanceThreshold;
    }

    @Operation(summary = "Message et règles du service (configuration centralisée)")
    @ApiResponse(responseCode = "200", description = "Message de bienvenue, bonus de bienvenue et seuil de solde faible")
    @GetMapping("/welcome")
    public Map<String, Object> welcome() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", welcomeMessage);
        body.put("welcomeBonus", welcomeBonus);
        body.put("lowBalanceThreshold", lowBalanceThreshold);
        return body;
    }
}
