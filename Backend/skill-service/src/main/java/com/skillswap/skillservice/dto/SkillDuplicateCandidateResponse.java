package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Paire de compétences du catalogue détectées comme doublons potentiels")
public record SkillDuplicateCandidateResponse(
    @Schema(description = "Identifiant de la compétence candidate à fusionner (source)", example = "18")
    Long sourceSkillId,

    @Schema(description = "Nom de la compétence source", example = "SpringBoot")
    String sourceSkillName,

    @Schema(description = "Identifiant de la compétence officielle cible", example = "1")
    Long targetSkillId,

    @Schema(description = "Nom de la compétence cible", example = "Spring Boot")
    String targetSkillName,

    @Schema(description = "Score de similarité lexicale (0 à 100)", example = "95")
    int similarityScore,

    @Schema(description = "Raison de la détection", example = "Noms identiques après normalisation (espaces/casse)")
    String reason
) {
}
