package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Résultat complet du moteur de matching (matchs mutuels 2-way et cercles triangulaires 3-way)")
public record SwapMatchingResponse(
    @Schema(description = "Identifiant Keycloak de l'utilisateur connecté", example = "amal-uuid")
    String userId,

    @Schema(description = "Nombre de matchs directs mutuels (A ↔ B)", example = "2")
    int directMatchesCount,

    @Schema(description = "Nombre de cercles d'échange triangulaires (A → B → C → A)", example = "3")
    int triangularCirclesCount,

    @Schema(description = "Matchs directs mutuels classés par score de compatibilité décroissant")
    List<SwapCircleResponse> directMatches,

    @Schema(description = "Cercles triangulaires à 3 membres classés par score de compatibilité décroissant")
    List<SwapCircleResponse> triangularCircles
) {
}
