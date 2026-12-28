package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.skillswap.credit.enums.HoldStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Réservation (escrow) de crédits")
public record HoldResponse(
        @Schema(description = "Identifiant technique", example = "1")
        Long id,
        @Schema(description = "Identifiant de l'échange (exchange-service)", example = "42")
        Long exchangeId,
        @Schema(description = "Identifiant Keycloak de l'apprenant (payeur)", example = "8f14e45f-ceea-467a-9575-a1b2c3d4e5f6")
        String learnerUserId,
        @Schema(description = "Identifiant Keycloak de l'enseignant (bénéficiaire)", example = "3c59dc04-8c6b-4a1e-9e3f-0a1b2c3d4e5f")
        String providerUserId,
        @Schema(description = "Montant en crédits-temps (1 crédit = 1 heure)", example = "2.00")
        BigDecimal amount,
        @Schema(description = "Statut de la réservation", example = "HELD")
        HoldStatus status,
        @Schema(description = "Date de création", example = "2026-12-28T10:15:30")
        LocalDateTime createdAt,
        @Schema(description = "Date de libération ou de remboursement", example = "2026-12-28T10:15:30")
        LocalDateTime resolvedAt
) {}
