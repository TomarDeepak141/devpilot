package com.devpilot.task.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.devpilot.task.entity.PullRequestRecord;

public interface PullRequestRecordRepository extends JpaRepository<PullRequestRecord, UUID> {
    Optional<PullRequestRecord> findByTaskId(UUID taskId);
}
