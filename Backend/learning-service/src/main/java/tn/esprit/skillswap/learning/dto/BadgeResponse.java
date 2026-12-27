package tn.esprit.skillswap.learning.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record BadgeResponse(
        @Schema(description = "Identifiant", example = "1")
        Long id,
        @Schema(description = "Code unique", example = "GOLD")
        String code,
        @Schema(description = "Nom du badge", example = "Badge Or")
        String name,
        @Schema(description = "Description du badge", example = "Excellence (score d'au moins 95 %)")
        String description,
        @Schema(description = "Score minimum pour obtenir le badge, en %", example = "95")
        int minScore
) {
}
