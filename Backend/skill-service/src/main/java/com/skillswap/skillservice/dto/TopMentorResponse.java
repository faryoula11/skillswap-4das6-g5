package com.skillswap.skillservice.dto;

import com.skillswap.skillservice.model.MentorBadge;
import com.skillswap.skillservice.model.SkillLevel;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Classement d'un mentor par fiabilité (endorsements et niveau d'expertise)")
public record TopMentorResponse(
    @Schema(description = "Identifiant de la déclaration UserSkill OFFERED", example = "10")
    Long userSkillId,

    @Schema(description = "Identifiant Keycloak du mentor", example = "amal-uuid")
    String mentorUserId,

    @Schema(description = "Identifiant de la compétence", example = "1")
    Long skillId,

    @Schema(description = "Nom de la compétence", example = "Spring Boot")
    String skillName,

    @Schema(description = "Nom de la catégorie", example = "Développement Web")
    String categoryName,

    @Schema(description = "Niveau d'expertise déclaré", example = "EXPERT")
    SkillLevel level,

    @Schema(description = "Nombre total d'endorsements reçus", example = "5")
    long endorsementCount,

    @Schema(description = "Badge dynamique du mentor", example = "TOP_MENTOR")
    MentorBadge mentorBadge,

    @Schema(description = "Libellé français du badge", example = "Top Mentor")
    String mentorBadgeLabel,

    @Schema(description = "Indique si l'utilisateur connecté a déjà recommandé ce mentor", example = "true")
    boolean endorsedByMe
) {
}
