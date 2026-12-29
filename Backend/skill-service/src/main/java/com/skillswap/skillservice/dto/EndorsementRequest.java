package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Requête optionnelle d'endorsement (parrainage) d'une compétence mentor")
public class EndorsementRequest {

    @Size(max = 255, message = "Le commentaire ne doit pas dépasser 255 caractères.")
    @Schema(description = "Commentaire court de recommandation (optionnel)",
            example = "Excellente pédagogie sur Spring Security et JWT !")
    private String comment;

    public EndorsementRequest() {
    }

    public EndorsementRequest(String comment) {
        this.comment = comment;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }
}
