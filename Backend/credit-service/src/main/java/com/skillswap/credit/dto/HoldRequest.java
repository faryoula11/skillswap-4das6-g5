package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Schema(description = "Demande de blocage (escrow) des crédits d'un échange")
public record HoldRequest(
        @Schema(description = "Identifiant de l'échange (exchange-service)", example = "42")
        @NotNull(message = "L'identifiant de l'échange est obligatoire")
        @Positive(message = "L'identifiant de l'échange doit être positif")
        Long exchangeId,

        @Schema(description = "Identifiant Keycloak de l'apprenant (payeur)", example = "8f14e45f-ceea-467a-9575-a1b2c3d4e5f6")
        @NotBlank(message = "L'identifiant de l'apprenant est obligatoire")
        @Size(max = 64, message = "L'identifiant de l'apprenant ne doit pas dépasser 64 caractères")
        String learnerUserId,

        @Schema(description = "Identifiant Keycloak de l'enseignant (bénéficiaire)", example = "3c59dc04-8c6b-4a1e-9e3f-0a1b2c3d4e5f")
        @NotBlank(message = "L'identifiant de l'enseignant est obligatoire")
        @Size(max = 64, message = "L'identifiant de l'enseignant ne doit pas dépasser 64 caractères")
        String providerUserId,

        @Schema(description = "Montant en crédits-temps (1 crédit = 1 heure)", example = "2.00")
        @NotNull(message = "Le montant est obligatoire")
        @DecimalMin(value = "0.01", message = "Le montant doit être au moins 0.01")
        @Digits(integer = 8, fraction = 2, message = "Le montant doit avoir au plus 8 chiffres entiers et 2 décimales")
        BigDecimal amount,

        @Schema(description = "Identifiant unique de l'opération, sert à éviter les doublons (idempotence)", example = "evt-2026-0001")
        @NotBlank(message = "L'identifiant d'événement est obligatoire")
        @Size(max = 64, message = "L'identifiant d'événement ne doit pas dépasser 64 caractères")
        String eventId
) {}
