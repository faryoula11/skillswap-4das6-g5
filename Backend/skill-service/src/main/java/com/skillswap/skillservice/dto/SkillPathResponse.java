package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Parcours d'apprentissage conseillé d'une compétence (prérequis ordonnés + débouchés)")
public record SkillPathResponse(
    @Schema(description = "Identifiant de la compétence cible", example = "6")
    Long skillId,

    @Schema(description = "Nom de la compétence cible", example = "Machine Learning")
    String skillName,

    @Schema(description = "Catégorie de la compétence cible", example = "Data & Intelligence Artificielle")
    String categoryName,

    @Schema(description = "Nombre total de prérequis dans le parcours", example = "1")
    int totalPrerequisites,

    @Schema(description = "Nombre de prérequis déjà maîtrisés par le membre connecté", example = "1")
    int masteredPrerequisites,

    @Schema(description = "Taux de préparation du membre (0 à 100%)", example = "100")
    int readinessPercent,

    @Schema(description = "Message synthétique de préparation", example = "Tu maîtrises déjà tous les prérequis pour te lancer !")
    String readinessMessage,

    @Schema(description = "Liste ordonnée des prérequis (des bases vers les prérequis directs)")
    List<SkillPathStepResponse> prerequisites,

    @Schema(description = "Compétences du catalogue débloquées après celle-ci")
    List<SkillPathStepResponse> nextSkills
) {
}
