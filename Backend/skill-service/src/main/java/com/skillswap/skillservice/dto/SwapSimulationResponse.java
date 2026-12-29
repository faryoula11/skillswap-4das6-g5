package com.skillswap.skillservice.dto;

import com.skillswap.skillservice.model.SkillLevel;
import com.skillswap.skillservice.model.SkillType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Résultat d'une simulation What-If (« Et si j'ajoutais cette compétence ? ») sans écriture en base")
public record SwapSimulationResponse(
    @Schema(description = "Identifiant de la compétence simulée", example = "4")
    Long skillId,

    @Schema(description = "Nom de la compétence simulée", example = "Docker")
    String skillName,

    @Schema(description = "Catégorie de la compétence", example = "Développement Web")
    String categoryName,

    @Schema(description = "Type simulé : OFFERED ou WANTED", example = "WANTED")
    SkillType simulatedType,

    @Schema(description = "Niveau simulé", example = "INTERMEDIATE")
    SkillLevel simulatedLevel,

    @Schema(description = "Vrai si la compétence est déjà active avec ce même type sur le profil")
    boolean alreadyDeclared,

    @Schema(description = "Vrai si la compétence est déjà active dans le type opposé (OFFERED/WANTED)")
    boolean oppositeTypeConflict,

    @Schema(description = "Synthèse lisible de l'impact de la simulation")
    String message,

    @Schema(description = "Nombre actuel de cercles (2-way + 3-way) avant simulation", example = "4")
    int currentTotalCircles,

    @Schema(description = "Nombre total de cercles après ajout fictif", example = "6")
    int simulatedTotalCircles,

    @Schema(description = "Nombre de nouveaux cercles débloqués par cet ajout", example = "2")
    int newlyUnlockedCount,

    @Schema(description = "Meilleur score de compatibilité parmi les nouveaux cercles débloqués (0 si aucun)", example = "90")
    int bestNewCompatibilityScore,

    @Schema(description = "Nouveaux échanges mutuels (2-Way) débloqués")
    List<SwapCircleResponse> newlyUnlockedDirectMatches,

    @Schema(description = "Nouveaux cercles triangulaires (3-Way) débloqués")
    List<SwapCircleResponse> newlyUnlockedTriangularCircles
) {}
