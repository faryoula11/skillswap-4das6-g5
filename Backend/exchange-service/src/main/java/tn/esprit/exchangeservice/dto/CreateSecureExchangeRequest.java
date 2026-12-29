
package tn.esprit.exchangeservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class CreateSecureExchangeRequest {

    @NotBlank
    @Schema(description = "Identifiant Keycloak du mentor choisi", example = "e4fc2436-21f0-4f33-b4b1-2dc00cc471da", requiredMode = Schema.RequiredMode.REQUIRED)
    private String receiverKeycloakId;
    @NotNull
    @Positive
    @Schema(description = "Identifiant de la compétence proposée", example = "3", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long skillId;

    public String getReceiverKeycloakId() {
        return receiverKeycloakId;
    }

    public void setReceiverKeycloakId(String receiverKeycloakId) {
        this.receiverKeycloakId = receiverKeycloakId;
    }

    public Long getSkillId() {
        return skillId;
    }

    public void setSkillId(Long skillId) {
        this.skillId = skillId;
    }
}
