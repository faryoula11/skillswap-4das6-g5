
package tn.esprit.exchangeservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.groups.Default;
import java.time.LocalDateTime;

public class ScheduleSessionRequest {

    // Rescheduling identifies the session in the URL.
    public interface Creation extends Default {}

    @NotNull(groups = Creation.class)
    @Positive(groups = Creation.class)
    @Schema(description = "Obligatoire uniquement à la création", example = "17", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Long exchangeId;
    @NotNull
    @Future
    @Schema(description = "Date et heure futures selon l’horloge du serveur, sans décalage UTC", example = "2030-06-20T14:00:00", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime scheduledAt;
    @NotNull
    @Positive
    @Schema(description = "Durée strictement positive en minutes", example = "60", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer durationMinutes;

    public Long getExchangeId() {
        return exchangeId;
    }

    public void setExchangeId(Long exchangeId) {
        this.exchangeId = exchangeId;
    }

    public LocalDateTime getScheduledAt() {
        return scheduledAt;
    }

    public void setScheduledAt(LocalDateTime scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(Integer durationMinutes) {
        this.durationMinutes = durationMinutes;
    }
}
