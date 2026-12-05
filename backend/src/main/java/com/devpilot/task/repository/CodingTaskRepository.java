package com.devpilot.task.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.devpilot.task.entity.CodingTask;

public interface CodingTaskRepository extends JpaRepository<CodingTask, UUID> {
    List<CodingTask> findAllByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);
    Optional<CodingTask> findByIdAndWorkspaceId(UUID id, UUID workspaceId);
}
