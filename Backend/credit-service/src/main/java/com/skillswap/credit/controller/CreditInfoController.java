package com.skillswap.credit.controller;

import com.skillswap.credit.config.CreditRules;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Montre d'où vient la configuration du service (TP Config Server) :
 * avec le Config Server lancé, les valeurs viennent de config/credit-service.yml,
 * sinon de l'application.yml local. Après un POST /actuator/refresh, les nouvelles
 * valeurs apparaissent ici sans redémarrage (bean {@link CreditRules} en @RefreshScope).
 */
@RestController
@RequestMapping("/api/credits")
@Tag(name = "Configuration", description = "Valeurs lues depuis le Config Server, rechargeables à chaud")
public class CreditInfoController {

    private final CreditRules rules;

    public CreditInfoController(CreditRules rules) {
        this.rules = rules;
    }

    @Operation(summary = "Message et règles du service (configuration centralisée)")
    @ApiResponse(responseCode = "200", description = "Message, bonus de bienvenue, seuil de solde faible et durée max d'une réservation")
    @GetMapping("/welcome")
    public Map<String, Object> welcome() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", rules.welcomeMessage());
        body.put("welcomeBonus", rules.welcomeBonus());
        body.put("lowBalanceThreshold", rules.lowBalanceThreshold());
        body.put("holdExpiryHours", rules.holdExpiryHours());
        return body;
    }
}
