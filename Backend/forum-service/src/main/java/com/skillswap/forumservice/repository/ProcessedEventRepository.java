package com.skillswap.forumservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.skillswap.forumservice.entity.ProcessedEvent;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
}
