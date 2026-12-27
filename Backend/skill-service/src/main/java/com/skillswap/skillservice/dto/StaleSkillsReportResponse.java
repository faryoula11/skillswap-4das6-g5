package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Rapport de fraîcheur et détection des offres inactives / fantômes")
public record StaleSkillsReportResponse(
    @Schema(description = "Seuil d'inactivité utilisé (en jours)", example = "90")
    int thresholdDays,

    @Schema(description = "Nombre total d'offres actives analysées", example = "4")
    int totalActiveOffered,

    @Schema(description = "Nombre d'offres inactives dépassant le seuil", example = "1")
    int staleCount,

    @Schema(description = "Nombre d'offres bientôt à vérifier", example = "1")
    int agingCount,

    @Schema(description = "Nombre d'offres récentes et à jour", example = "2")
    int freshCount,

    @Schema(description = "Détail des offres triées de la plus ancienne à la plus récente")
    List<StaleUserSkillResponse> offers
) {
}
