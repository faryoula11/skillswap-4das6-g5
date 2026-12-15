package com.skillswap.recommendationservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Statistiques globales du graphe Neo4j de recommendation-service (ADMIN)")
public record GraphStatsResponse(
    @Schema(description = "Nombre total de nœuds Member dans Neo4j", example = "12")
    long totalMembers,

    @Schema(description = "Nombre total de nœuds Skill dans Neo4j", example = "14")
    long totalSkills,

    @Schema(description = "Nombre de relations OFFERS (alimentées par skill-service)", example = "20")
    long totalOffersRelations,

    @Schema(description = "Nombre de relations WANTS (alimentées par skill-service)", example = "15")
    long totalWantsRelations,

    @Schema(description = "Nombre de relations LEARNED (alimentées par exchange-service)", example = "8")
    long totalLearnedRelations,

    @Schema(description = "Nombre de relations RATED (alimentées par review-service)", example = "6")
    long totalRatedRelations
) {
}
