package com.skillswap.skillservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Requête ADMIN de fusion d'une compétence doublon vers une compétence officielle")
public class SkillMergeRequest {

    @NotNull(message = "L'identifiant de la compétence source (doublon) est obligatoire.")
    @Schema(description = "Identifiant de la compétence doublon à absorber et supprimer", example = "18")
    private Long sourceSkillId;

    @NotNull(message = "L'identifiant de la compétence cible (officielle) est obligatoire.")
    @Schema(description = "Identifiant de la compétence officielle à conserver", example = "1")
    private Long targetSkillId;

    public SkillMergeRequest() {
    }

    public SkillMergeRequest(Long sourceSkillId, Long targetSkillId) {
        this.sourceSkillId = sourceSkillId;
        this.targetSkillId = targetSkillId;
    }

    public Long getSourceSkillId() {
        return sourceSkillId;
    }

    public void setSourceSkillId(Long sourceSkillId) {
        this.sourceSkillId = sourceSkillId;
    }

    public Long getTargetSkillId() {
        return targetSkillId;
    }

    public void setTargetSkillId(Long targetSkillId) {
        this.targetSkillId = targetSkillId;
    }
}
