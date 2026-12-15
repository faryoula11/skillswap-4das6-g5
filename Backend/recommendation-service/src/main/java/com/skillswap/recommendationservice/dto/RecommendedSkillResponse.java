package com.skillswap.recommendationservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Compétence recommandée à apprendre via le graphe Neo4j (filtrage collaboratif)")
public record RecommendedSkillResponse(
    @Schema(description = "Identifiant de la compétence", example = "4")
    Long skillId,

    @Schema(description = "Nom de la compétence", example = "Docker")
    String skillName,

    @Schema(description = "Nombre de pairs similaires ayant appris ou recherché cette compétence", example = "3")
    long similarPeersCount,

    @Schema(description = "Nombre de mentors actifs offrant cette compétence dans le graphe", example = "2")
    long availableMentorsCount,

    @Schema(description = "Explication de la recommandation",
            example = "Recommandée par filtrage collaboratif : 3 membre(s) au profil proche ont appris cette compétence.")
    String reason
) {
}
