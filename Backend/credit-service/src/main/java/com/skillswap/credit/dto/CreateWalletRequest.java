package com.skillswap.credit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Schema(description = "Création manuelle d'un portefeuille (ADMIN)")
public record CreateWalletRequest(
        @Schema(description = "Identifiant Keycloak (sub) de l'utilisateur", example = "8f14e45f-ceea-467a-9575-a1b2c3d4e5f6")
        @NotBlank(message = "L'identifiant utilisateur est obligatoire")
        @Size(max = 64, message = "L'identifiant utilisateur ne doit pas dépasser 64 caractères")
        String userId,

        @Schema(description = "Solde initial (optionnel, sinon bonus de bienvenue)", example = "3.00")
        @DecimalMin(value = "0.00", message = "Le solde initial ne peut pas être négatif")
        @Digits(integer = 8, fraction = 2, message = "Format de montant invalide")
        BigDecimal initialCredits
) {}
