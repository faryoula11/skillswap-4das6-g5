package com.skillswap.recommendationservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Enseignant recommandé pour une compétence donnée (note moyenne + nombre d'échanges)")
public record RecommendedTeacherResponse(
    @Schema(description = "Identifiant Keycloak de l'enseignant", example = "amal-uuid")
    String userId,

    @Schema(description = "Identifiant de la compétence", example = "1")
    Long skillId,

    @Schema(description = "Nom de la compétence", example = "Spring Boot")
    String skillName,

    @Schema(description = "Niveau déclaré par l'enseignant", example = "EXPERT")
    String level,

    @Schema(description = "Note moyenne reçue via les avis (0.0 si aucun avis)", example = "4.8")
    double averageRating,

    @Schema(description = "Nombre d'échanges complétés sur cette compétence", example = "5")
    long completedExchanges
) {
}
