
package tn.esprit.exchangeservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tn.esprit.exchangeservice.Entities.ExchangeStatus;
import java.time.LocalDateTime;

public class ExchangeResponse {

    @Schema(example = "17")
    private Long id;
    private Long requesterId;
    private Long receiverId;
    @Schema(example = "3")
    private Long skillId;
    @Schema(example = "PENDING")
    private ExchangeStatus status;
    @Schema(example = "2026-12-19T09:00:00")
    private LocalDateTime createdAt;
    private LocalDateTime completedAt;

    @Schema(example = "44151dc7-ab61-4443-a2f9-84988030d0bf")
    private String requesterKeycloakId;
    @Schema(example = "e4fc2436-21f0-4f33-b4b1-2dc00cc471da")
    private String receiverKeycloakId;

    public ExchangeResponse(
            Long id,
            Long requesterId,
            Long receiverId,
            Long skillId,
            ExchangeStatus status,
            LocalDateTime createdAt,
            LocalDateTime completedAt,
            String requesterKeycloakId,
            String receiverKeycloakId) {

        this.id = id;
        this.requesterId = requesterId;
        this.receiverId = receiverId;
        this.skillId = skillId;
        this.status = status;
        this.createdAt = createdAt;
        this.completedAt = completedAt;
        this.requesterKeycloakId = requesterKeycloakId;
        this.receiverKeycloakId = receiverKeycloakId;
    }

    public String getRequesterKeycloakId() {
        return requesterKeycloakId;
    }

    public String getReceiverKeycloakId() {
        return receiverKeycloakId;
    }
    public Long getId() {
        return id;
    }

    public Long getRequesterId() {
        return requesterId;
    }

    public Long getReceiverId() {
        return receiverId;
    }

    public Long getSkillId() {
        return skillId;
    }

    public ExchangeStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }
}
