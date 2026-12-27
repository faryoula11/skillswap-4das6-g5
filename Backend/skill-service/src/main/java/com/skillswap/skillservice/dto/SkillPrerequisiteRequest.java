package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Requête d'ajout d'un prérequis pédagogique entre deux compétences du catalogue")
public class SkillPrerequisiteRequest {

    @NotNull(message = "L'identifiant de la compétence prérequise est obligatoire.")
    @Schema(description = "Identifiant de la compétence prérequise", example = "5")
    private Long prerequisiteSkillId;

    @Size(max = 250, message = "La raison ne doit pas dépasser 250 caractères.")
    @Schema(description = "Explication pédagogique courte", example = "Les bases de Python et NumPy facilitent l'entraînement des modèles.")
    private String reason;

    @Schema(description = "Indique si le prérequis est indispensable (true) ou simplement recommandé (false)", example = "true")
    private boolean mandatory;

    public SkillPrerequisiteRequest() {
    }

    public SkillPrerequisiteRequest(Long prerequisiteSkillId, String reason, boolean mandatory) {
        this.prerequisiteSkillId = prerequisiteSkillId;
        this.reason = reason;
        this.mandatory = mandatory;
    }

    public Long getPrerequisiteSkillId() {
        return prerequisiteSkillId;
    }

    public void setPrerequisiteSkillId(Long prerequisiteSkillId) {
        this.prerequisiteSkillId = prerequisiteSkillId;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public boolean isMandatory() {
        return mandatory;
    }

    public void setMandatory(boolean mandatory) {
        this.mandatory = mandatory;
    }
}
