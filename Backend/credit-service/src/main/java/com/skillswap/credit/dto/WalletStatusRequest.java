package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.skillswap.credit.enums.WalletStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Changement de statut d'un portefeuille")
public record WalletStatusRequest(
        @Schema(description = "Statut du portefeuille", example = "ACTIVE")
        @NotNull(message = "Le statut du portefeuille est obligatoire")
        WalletStatus status,

        @Schema(description = "Motif du changement de statut", example = "Activité suspecte")
        @Size(max = 255, message = "Le motif ne doit pas dépasser 255 caractères")
        String reason
) {}
