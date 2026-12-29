package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.skillswap.credit.enums.TransactionStatus;
import com.skillswap.credit.enums.TransactionType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Ligne de l'historique des transactions")
public record TransactionResponse(
        @Schema(description = "Identifiant technique", example = "1")
        Long id,
        @Schema(description = "Identifiant du portefeuille", example = "1")
        Long walletId,
        @Schema(description = "Identifiant de l'échange (exchange-service)", example = "42")
        Long exchangeId,
        @Schema(description = "Type de transaction", example = "TRANSFER_IN")
        TransactionType type,
        @Schema(description = "Montant en crédits-temps (1 crédit = 1 heure)", example = "2.00")
        BigDecimal amount,
        @Schema(description = "Solde après l'opération", example = "5.00")
        BigDecimal balanceAfter,
        @Schema(description = "Statut de la transaction", example = "COMPLETED")
        TransactionStatus status,
        @Schema(description = "Libellé libre de l'opération", example = "Bonus de participation")
        String description,
        @Schema(description = "Date de création", example = "2026-12-28T10:15:30")
        LocalDateTime createdAt
) {}
