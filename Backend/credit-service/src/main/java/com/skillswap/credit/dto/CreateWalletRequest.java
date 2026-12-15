package com.skillswap.credit.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CreateWalletRequest(
        @NotBlank(message = "L'identifiant utilisateur est obligatoire")
        @Size(max = 64, message = "L'identifiant utilisateur ne doit pas dépasser 64 caractères")
        String userId,

        @DecimalMin(value = "0.00", message = "Le solde initial ne peut pas être négatif")
        @Digits(integer = 8, fraction = 2, message = "Format de montant invalide")
        BigDecimal initialCredits
) {}
