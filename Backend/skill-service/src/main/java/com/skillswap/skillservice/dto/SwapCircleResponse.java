package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Cercle d'échange mutuel (2 membres A↔B) ou triangulaire (3 membres A→B→C→A)")
public record SwapCircleResponse(
    @Schema(description = "Type de cercle : DIRECT_2_WAY ou TRIANGULAR_3_WAY", example = "TRIANGULAR_3_WAY")
    String circleType,

    @Schema(description = "Score global de compatibilité (0 à 100)", example = "92")
    int compatibilityScore,

    @Schema(description = "Résumé lisible de la chaîne d'échange",
            example = "user-A enseigne Spring Boot à user-B → user-B enseigne Docker à user-C → user-C enseigne Figma UI/UX à user-A")
    String summary,

    @Schema(description = "Liste ordonnée des étapes d'échange formant le cycle")
    List<SwapHopResponse> hops
) {
}
