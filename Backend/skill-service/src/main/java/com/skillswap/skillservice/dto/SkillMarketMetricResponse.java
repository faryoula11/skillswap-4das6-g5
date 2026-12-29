package com.skillswap.skillservice.dto;

import com.skillswap.skillservice.model.MarketStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Indicateurs offre/demande et rareté pédagogique d'une compétence dans skill-service")
public record SkillMarketMetricResponse(
    @Schema(description = "Identifiant de la compétence", example = "1")
    Long skillId,

    @Schema(description = "Nom de la compétence", example = "Docker")
    String skillName,

    @Schema(description = "Nom de la catégorie", example = "Développement Web")
    String categoryName,

    @Schema(description = "Nombre de mentors actifs qui offrent cette compétence", example = "1")
    long offeredCount,

    @Schema(description = "Nombre d'apprenants actifs qui recherchent cette compétence", example = "4")
    long wantedCount,

    @Schema(description = "Nombre de mentors de niveau EXPERT sur cette compétence", example = "0")
    long expertMentorsCount,

    @Schema(description = "Indice de tension (demande / offre)", example = "4.0")
    double tensionIndex,

    @Schema(description = "Score interne de rareté pédagogique (0 à 100), pondéré par le niveau réel des mentors (EXPERT/INTERMEDIATE/BEGINNER)", example = "85")
    int pedagogicalRarityScore,

    @Schema(description = "Libellé de rareté pédagogique : Très rare, Rare, Modérée, Abondante", example = "Très rare")
    String pedagogicalRarityLabel,

    @Schema(description = "Statut du marché : PENURIE_CRITIQUE, HAUTE_DEMANDE, EQUILIBRE, SATURE, INACTIF", example = "PENURIE_CRITIQUE")
    MarketStatus marketStatus,

    @Schema(description = "Indicateur décisionnel de multiplicateur de crédit (à la discrétion de credit-service)", example = "1.5")
    double suggestedCreditMultiplier,

    @Schema(description = "Recommandation actionnable générée automatiquement")
    String recommendation
) {
}
