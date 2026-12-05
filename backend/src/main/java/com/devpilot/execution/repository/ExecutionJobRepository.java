package com.devpilot.execution.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.devpilot.execution.entity.ExecutionJob;

public interface ExecutionJobRepository extends JpaRepository<ExecutionJob, UUID> {
    List<ExecutionJob> findAllByTaskIdOrderByCreatedAtDesc(UUID taskId);
    Optional<ExecutionJob> findByIdAndTaskId(UUID id, UUID taskId);
}
