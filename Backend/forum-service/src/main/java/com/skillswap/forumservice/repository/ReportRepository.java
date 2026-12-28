package com.skillswap.forumservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.skillswap.forumservice.entity.Report;
import com.skillswap.forumservice.entity.ReportStatus;
import com.skillswap.forumservice.entity.ReportTarget;

public interface ReportRepository extends JpaRepository<Report, Long> {

    boolean existsByTargetTypeAndTargetIdAndReporterId(ReportTarget targetType, Long targetId, String reporterId);

    Page<Report> findByStatus(ReportStatus status, Pageable pageable);

    long countByStatus(ReportStatus status);
}
