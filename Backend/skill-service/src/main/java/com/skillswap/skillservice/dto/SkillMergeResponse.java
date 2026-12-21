package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Bilan transactionnel de la fusion d'une compétence doublon vers la compétence cible")
public record SkillMergeResponse(
    @Schema(description = "Identifiant de l'ancienne compétence doublon supprimée", example = "18")
    Long sourceSkillId,

    @Schema(description = "Nom de l'ancienne compétence doublon supprimée", example = "SpringBoot")
    String sourceSkillName,

    @Schema(description = "Identifiant de la compétence officielle conservée", example = "1")
    Long targetSkillId,

    @Schema(description = "Nom de la compétence officielle conservée", example = "Spring Boot")
    String targetSkillName,

    @Schema(description = "Nombre de UserSkill réaffectés directement vers la cible", example = "3")
    int reassignedUserSkills,

    @Schema(description = "Nombre de UserSkill déjà présents sur la cible et fusionnés sans doublon", example = "1")
    int mergedUserSkills,

    @Schema(description = "Nombre d'endorsements migrés vers la cible", example = "2")
    int migratedEndorsements,

    @Schema(description = "État final de la compétence cible après fusion")
    SkillResponse targetSkill
) {
}
