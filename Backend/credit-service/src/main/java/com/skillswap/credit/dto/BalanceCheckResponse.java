package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Résultat de la vérification de solde")
public record BalanceCheckResponse(
        @Schema(description = "Identifiant Keycloak (sub) de l'utilisateur", example = "8f14e45f-ceea-467a-9575-a1b2c3d4e5f6")
        String userId,
        @Schema(description = "Montant demandé", example = "2.00")
        BigDecimal requiredAmount,
        @Schema(description = "Solde disponible (hors crédits bloqués)", example = "3.00")
        BigDecimal availableBalance,
        @Schema(description = "Vrai si le solde couvre le montant", example = "true")
        boolean sufficient,
        @Schema(description = "Vrai si le portefeuille est ACTIVE", example = "true")
        boolean walletActive
) {}
