package com.skillswap.skillservice.dto;

import com.skillswap.skillservice.model.OfferFreshnessStatus;
import com.skillswap.skillservice.model.SkillLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Analyse de fraîcheur d'une compétence OFFERED active")
public record StaleUserSkillResponse(
    @Schema(description = "Identifiant de la déclaration UserSkill", example = "12")
    Long userSkillId,

    @Schema(description = "Identifiant du membre propriétaire", example = "amal-sub")
    String userId,

    @Schema(description = "Identifiant de la compétence", example = "1")
    Long skillId,

    @Schema(description = "Nom de la compétence", example = "Spring Boot")
    String skillName,

    @Schema(description = "Catégorie", example = "Développement Web")
    String categoryName,

    @Schema(description = "Niveau déclaré", example = "EXPERT")
    SkillLevel level,

    @Schema(description = "Dernière mise à jour ou confirmation de disponibilité")
    Instant lastUpdatedAt,

    @Schema(description = "Nombre de jours écoulés depuis la dernière activité", example = "105")
    long daysSinceUpdate,

    @Schema(description = "Nombre de recommandations reçues", example = "0")
    long endorsementCount,

    @Schema(description = "Statut de fraîcheur : FRESH, AGING ou STALE", example = "STALE")
    OfferFreshnessStatus freshnessStatus,

    @Schema(description = "Libellé naturel du statut", example = "Inactive — à actualiser ou archiver")
    String freshnessLabel,

    @Schema(description = "Action suggérée au membre")
    String suggestedAction
) {
}
