package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "Statistiques globales des crédits")
public record CreditStatsResponse(
        @Schema(description = "Nombre total de portefeuilles", example = "12")
        long totalWallets,
        @Schema(description = "Portefeuilles actifs", example = "10")
        long activeWallets,
        @Schema(description = "Portefeuilles gelés", example = "1")
        long frozenWallets,
        @Schema(description = "Portefeuilles clôturés", example = "1")
        long closedWallets,
        @Schema(description = "Somme des soldes disponibles", example = "48.50")
        BigDecimal totalCirculatingBalance,
        @Schema(description = "Somme des crédits bloqués", example = "6.00")
        BigDecimal totalHeldCredits,
        @Schema(description = "Nombre de réservations en cours", example = "1")
        long activeHoldsCount,
        @Schema(description = "Nombre total de transactions", example = "87")
        long totalTransactionsCount
) {}
