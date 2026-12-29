package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.skillswap.credit.enums.WalletStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Résumé détaillé du portefeuille")
public record WalletSummaryResponse(
        @Schema(description = "Identifiant technique", example = "1")
        Long id,
        @Schema(description = "Identifiant Keycloak (sub) de l'utilisateur", example = "8f14e45f-ceea-467a-9575-a1b2c3d4e5f6")
        String userId,
        @Schema(description = "Solde disponible (hors crédits bloqués)", example = "3.00")
        BigDecimal availableBalance,
        @Schema(description = "Crédits bloqués en escrow", example = "2.00")
        BigDecimal heldBalance,
        @Schema(description = "Solde disponible + crédits bloqués", example = "5.00")
        BigDecimal totalBalance,
        @Schema(description = "Total des crédits gagnés", example = "4.00")
        BigDecimal totalEarned,
        @Schema(description = "Total des crédits dépensés", example = "2.00")
        BigDecimal totalSpent,
        @Schema(description = "Statut du portefeuille", example = "ACTIVE")
        WalletStatus status,
        @Schema(description = "Vrai si le solde est sous le seuil d'alerte", example = "false")
        boolean lowBalance,
        @Schema(description = "Seuil d'alerte de solde faible", example = "1.00")
        BigDecimal lowBalanceThreshold,
        @Schema(description = "Nombre de réservations en cours", example = "1")
        long activeHoldsCount,
        @Schema(description = "Date de création", example = "2026-12-28T10:15:30")
        LocalDateTime createdAt,
        @Schema(description = "Date de dernière modification", example = "2026-12-28T10:15:30")
        LocalDateTime updatedAt
) {}
