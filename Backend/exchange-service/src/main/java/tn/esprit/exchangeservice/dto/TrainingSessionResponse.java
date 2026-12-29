
package tn.esprit.exchangeservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tn.esprit.exchangeservice.Entities.SessionStatus;
import tn.esprit.exchangeservice.Entities.TrainingSession;

import java.time.LocalDateTime;

public class TrainingSessionResponse {

    @Schema(example = "42")
    private Long id;
    @Schema(example = "17")
    private Long exchangeId;
    @Schema(example = "2030-06-20T14:00:00")
    private LocalDateTime scheduledAt;
    @Schema(example = "60")
    private Integer durationMinutes;
    private String meetingLink;
    @Schema(example = "SCHEDULED")
    private SessionStatus status;
    @Schema(example = "false")
    private boolean requesterConfirmed;
    @Schema(example = "false")
    private boolean receiverConfirmed;
    private LocalDateTime completedAt;

    public TrainingSessionResponse(TrainingSession session) {
        this.id = session.getId();
        this.exchangeId = session.getExchangeId();
        this.scheduledAt = session.getScheduledAt();
        this.durationMinutes = session.getDurationMinutes();
        this.meetingLink = session.getMeetingLink();
        this.status = session.getStatus();
        this.requesterConfirmed = session.isRequesterConfirmed();
        this.receiverConfirmed = session.isReceiverConfirmed();
        this.completedAt = session.getCompletedAt();
    }

    public Long getId() { return id; }
    public Long getExchangeId() { return exchangeId; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public String getMeetingLink() { return meetingLink; }
    public SessionStatus getStatus() { return status; }
    public boolean isRequesterConfirmed() { return requesterConfirmed; }
    public boolean isReceiverConfirmed() { return receiverConfirmed; }
    public LocalDateTime getCompletedAt() { return completedAt; }
}
