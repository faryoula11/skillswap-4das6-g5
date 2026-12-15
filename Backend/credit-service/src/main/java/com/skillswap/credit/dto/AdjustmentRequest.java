package com.skillswap.credit.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record AdjustmentRequest(
        @NotBlank(message = "L'identifiant utilisateur est obligatoire")
        @Size(max = 64, message = "L'identifiant utilisateur ne doit pas dépasser 64 caractères")
        String userId,

        @NotNull(message = "Le montant est obligatoire")
        @DecimalMin(value = "0.01", message = "Le montant doit être au moins 0.01")
        @Digits(integer = 8, fraction = 2, message = "Le montant doit avoir au plus 8 chiffres entiers et 2 décimales")
        BigDecimal amount,

        @NotBlank(message = "L'identifiant d'événement est obligatoire")
        @Size(max = 64, message = "L'identifiant d'événement ne doit pas dépasser 64 caractères")
        String eventId,

        @Size(max = 255, message = "La description ne doit pas dépasser 255 caractères")
        String description
) {}
