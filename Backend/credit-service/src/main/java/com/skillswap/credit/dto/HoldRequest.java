package com.skillswap.credit.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record HoldRequest(
        @NotNull(message = "L'identifiant de l'échange est obligatoire")
        @Positive(message = "L'identifiant de l'échange doit être positif")
        Long exchangeId,

        @NotBlank(message = "L'identifiant de l'apprenant est obligatoire")
        @Size(max = 64, message = "L'identifiant de l'apprenant ne doit pas dépasser 64 caractères")
        String learnerUserId,

        @NotBlank(message = "L'identifiant de l'enseignant est obligatoire")
        @Size(max = 64, message = "L'identifiant de l'enseignant ne doit pas dépasser 64 caractères")
        String providerUserId,

        @NotNull(message = "Le montant est obligatoire")
        @DecimalMin(value = "0.01", message = "Le montant doit être au moins 0.01")
        @Digits(integer = 8, fraction = 2, message = "Le montant doit avoir au plus 8 chiffres entiers et 2 décimales")
        BigDecimal amount,

        @NotBlank(message = "L'identifiant d'événement est obligatoire")
        @Size(max = 64, message = "L'identifiant d'événement ne doit pas dépasser 64 caractères")
        String eventId
) {}
