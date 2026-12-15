package com.skillswap.credit.dto;

import com.skillswap.credit.enums.WalletStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record WalletStatusRequest(
        @NotNull(message = "Le statut du portefeuille est obligatoire")
        WalletStatus status,

        @Size(max = 255, message = "Le motif ne doit pas dépasser 255 caractères")
        String reason
) {}
