package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Libération ou remboursement d'une réservation")
public record ResolveHoldRequest(
        @Schema(description = "Identifiant unique de l'opération, sert à éviter les doublons (idempotence)", example = "evt-2026-0001")
        @NotBlank(message = "L'identifiant d'événement est obligatoire")
        String eventId
) {}
