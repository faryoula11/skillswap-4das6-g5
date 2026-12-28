package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.skillswap.credit.enums.WalletStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Portefeuille de crédits-temps")
public record WalletResponse(
        @Schema(description = "Identifiant technique", example = "1")
        Long id,
        @Schema(description = "Identifiant Keycloak (sub) de l'utilisateur", example = "8f14e45f-ceea-467a-9575-a1b2c3d4e5f6")
        String userId,
        @Schema(description = "Solde disponible", example = "5.00")
        BigDecimal balance,
        @Schema(description = "Total des crédits gagnés", example = "4.00")
        BigDecimal totalEarned,
        @Schema(description = "Total des crédits dépensés", example = "2.00")
        BigDecimal totalSpent,
        @Schema(description = "Statut du portefeuille", example = "ACTIVE")
        WalletStatus status,
        @Schema(description = "Date de création", example = "2026-12-28T10:15:30")
        LocalDateTime createdAt,
        @Schema(description = "Date de dernière modification", example = "2026-12-28T10:15:30")
        LocalDateTime updatedAt
) {}
