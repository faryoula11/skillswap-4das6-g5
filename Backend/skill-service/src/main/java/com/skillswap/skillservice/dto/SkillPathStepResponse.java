package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Étape d'un parcours pédagogique (prérequis ou compétence débloquée)")
public record SkillPathStepResponse(
    @Schema(description = "Ordre dans le parcours (1 = base fondamentale)", example = "1")
    int stepOrder,

    @Schema(description = "Identifiant de la compétence", example = "5")
    Long skillId,

    @Schema(description = "Nom de la compétence", example = "Python Data Science")
    String skillName,

    @Schema(description = "Catégorie de la compétence", example = "Data & Intelligence Artificielle")
    String categoryName,

    @Schema(description = "Pourquoi cette étape est utile", example = "Maîtriser Python, NumPy et Pandas permet d'entraîner des modèles.")
    String reason,

    @Schema(description = "Prérequis indispensable (true) ou recommandé (false)", example = "true")
    boolean mandatory,

    @Schema(description = "Indique si le membre connecté propose déjà cette compétence", example = "false")
    boolean alreadyMastered
) {
}
