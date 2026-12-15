package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Détail d'une recommandation (endorsement) laissée par un pair")
public record EndorsementItemResponse(
    @Schema(description = "Identifiant de l'endorsement", example = "1")
    Long id,

    @Schema(description = "Identifiant Keycloak du pair ayant recommandé le mentor", example = "feryel-uuid")
    String endorserUserId,

    @Schema(description = "Commentaire court de recommandation", example = "Très claire dans ses explications !")
    String comment,

    @Schema(description = "Date de l'endorsement")
    Instant createdAt
) {
}
