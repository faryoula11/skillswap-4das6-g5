package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Radar économique global Offre / Demande du marché des compétences SkillSwap")
public record MarketRadarResponse(
    @Schema(description = "Nombre total de compétences analysées", example = "14")
    int totalSkillsAnalyzed,

    @Schema(description = "Nombre de compétences en pénurie critique de mentors", example = "3")
    long criticalShortagesCount,

    @Schema(description = "Nombre de compétences en haute demande", example = "2")
    long highDemandCount,

    @Schema(description = "Nombre de compétences équilibrées", example = "4")
    long balancedCount,

    @Schema(description = "Nombre de compétences saturées en mentors", example = "1")
    long saturatedCount,

    @Schema(description = "Détail par compétence trié par indice de tension décroissant")
    List<SkillMarketMetricResponse> skills
) {
}
