package com.skillswap.skillservice.dto;

import com.skillswap.skillservice.model.MentorBadge;
import com.skillswap.skillservice.model.SkillLevel;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Étape unidirectionnelle d'un cercle d'échange : un mentor enseigne une compétence à un apprenant")
public record SwapHopResponse(
    @Schema(description = "Identifiant Keycloak du mentor qui enseigne", example = "amal-uuid")
    String fromUserId,

    @Schema(description = "Identifiant Keycloak de l'apprenant qui reçoit", example = "molka-uuid")
    String toUserId,

    @Schema(description = "Identifiant de la déclaration UserSkill OFFERED du mentor", example = "12")
    Long mentorUserSkillId,

    @Schema(description = "Identifiant de la compétence échangée", example = "1")
    Long skillId,

    @Schema(description = "Nom de la compétence échangée", example = "Spring Boot")
    String skillName,

    @Schema(description = "Nom de la catégorie", example = "Développement Web")
    String categoryName,

    @Schema(description = "Niveau déclaré par le mentor", example = "EXPERT")
    SkillLevel mentorLevel,

    @Schema(description = "Niveau visé par l'apprenant", example = "BEGINNER")
    SkillLevel learnerTargetLevel,

    @Schema(description = "Badge de fiabilité du mentor", example = "MENTOR_VERIFIE")
    MentorBadge mentorBadge
) {
}
