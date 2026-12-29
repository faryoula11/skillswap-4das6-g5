package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Schema(description = "Ajout de crédits par un administrateur")
public record AdjustmentRequest(
        @Schema(description = "Identifiant Keycloak (sub) de l'utilisateur", example = "8f14e45f-ceea-467a-9575-a1b2c3d4e5f6")
        @NotBlank(message = "L'identifiant utilisateur est obligatoire")
        @Size(max = 64, message = "L'identifiant utilisateur ne doit pas dépasser 64 caractères")
        String userId,

        @Schema(description = "Montant en crédits-temps (1 crédit = 1 heure)", example = "2.00")
        @NotNull(message = "Le montant est obligatoire")
        @DecimalMin(value = "0.01", message = "Le montant doit être au moins 0.01")
        @Digits(integer = 8, fraction = 2, message = "Le montant doit avoir au plus 8 chiffres entiers et 2 décimales")
        BigDecimal amount,

        @Schema(description = "Identifiant unique de l'opération, sert à éviter les doublons (idempotence)", example = "evt-2026-0001")
        @NotBlank(message = "L'identifiant d'événement est obligatoire")
        @Size(max = 64, message = "L'identifiant d'événement ne doit pas dépasser 64 caractères")
        String eventId,

        @Schema(description = "Libellé libre de l'opération", example = "Bonus de participation")
        @Size(max = 255, message = "La description ne doit pas dépasser 255 caractères")
        String description
) {}
