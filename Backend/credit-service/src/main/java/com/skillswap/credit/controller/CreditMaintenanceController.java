package com.skillswap.credit.controller;

import com.skillswap.credit.config.CreditRules;
import com.skillswap.credit.service.HoldExpiryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** Maintenance des réservations (ADMIN) : déclencher tout de suite l'expiration automatique. */
@RestController
@RequestMapping("/api/credits/admin/holds")
@Tag(name = "Crédits & Portefeuille", description = "Gestion des portefeuilles de crédits-temps, réservations (escrow) et transactions")
public class CreditMaintenanceController {

    private final HoldExpiryService holdExpiryService;
    private final CreditRules rules;

    public CreditMaintenanceController(HoldExpiryService holdExpiryService, CreditRules rules) {
        this.holdExpiryService = holdExpiryService;
        this.rules = rules;
    }

    @Operation(summary = "Rembourser maintenant les réservations expirées (ADMIN)",
            description = "Même traitement que la tâche planifiée : les réservations HELD depuis plus de "
                    + "credit.hold-expiry-hours heures sont remboursées à l'apprenant.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Nombre de réservations remboursées"),
            @ApiResponse(responseCode = "401", description = "Jeton JWT absent ou invalide", content = @Content(schema = @Schema(hidden = true))),
            @ApiResponse(responseCode = "403", description = "Rôle ADMIN ou credit_admin requis",
                    content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/expire")
    @PreAuthorize("hasAnyRole('ADMIN', 'credit_admin')")
    public Map<String, Object> expireNow() {
        int refunded = holdExpiryService.expireStaleHolds();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("refundedHolds", refunded);
        body.put("holdExpiryHours", rules.holdExpiryHours());
        return body;
    }
}
