package com.skillswap.skillservice.dto;

import com.skillswap.skillservice.model.MentorBadge;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Synthèse des endorsements et badge dynamique d'une compétence mentor")
public record EndorsementSummaryResponse(
    @Schema(description = "Identifiant de la déclaration UserSkill", example = "10")
    Long userSkillId,

    @Schema(description = "Identifiant Keycloak du mentor", example = "amal-uuid")
    String mentorUserId,

    @Schema(description = "Nom de la compétence", example = "Spring Boot")
    String skillName,

    @Schema(description = "Nombre total d'endorsements reçus", example = "3")
    long endorsementCount,

    @Schema(description = "Badge dynamique calculé automatiquement", example = "MENTOR_VERIFIE")
    MentorBadge mentorBadge,

    @Schema(description = "Libellé français du badge", example = "Mentor Vérifié")
    String mentorBadgeLabel,

    @Schema(description = "Indique si l'utilisateur connecté a déjà endorsé cette compétence", example = "true")
    boolean endorsedByMe,

    @Schema(description = "Liste des endorsements récents")
    List<EndorsementItemResponse> endorsements
) {
}
