package com.skillswap.forumservice.dto;

import com.skillswap.forumservice.entity.Report;
import com.skillswap.forumservice.entity.ReportStatus;
import com.skillswap.forumservice.entity.ReportTarget;

import java.time.LocalDateTime;

public record ReportResponse(
        Long id,
        ReportTarget targetType,
        Long targetId,
        String reporterId,
        String reason,
        ReportStatus status,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt,
        Long topicId) {

    /** topicId : le sujet à ouvrir pour voir le contenu signalé (null si le contenu a été supprimé). */
    public static ReportResponse from(Report r, Long topicId) {
        return new ReportResponse(r.getId(), r.getTargetType(), r.getTargetId(), r.getReporterId(),
                r.getReason(), r.getStatus(), r.getCreatedAt(), r.getResolvedAt(), topicId);
    }
}
