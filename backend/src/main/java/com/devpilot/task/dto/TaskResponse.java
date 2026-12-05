package com.devpilot.task.dto;

import java.time.Instant;
import java.util.UUID;

import com.devpilot.task.entity.CodingTask;
import com.devpilot.task.entity.TaskStatus;

public record TaskResponse(
        UUID id, UUID workspaceId, UUID repositoryId, UUID createdBy,
        String title, String description, TaskStatus status, String planJson,
        String failureReason, Instant createdAt, Instant updatedAt,
        Instant startedAt, Instant completedAt
) {
    public static TaskResponse from(CodingTask task) {
        return new TaskResponse(task.getId(), task.getWorkspaceId(), task.getWorkspaceRepositoryId(),
                task.getCreatedBy(), task.getTitle(), task.getDescription(), task.getStatus(),
                task.getPlanJson(), task.getFailureReason(), task.getCreatedAt(),
                task.getUpdatedAt(), task.getStartedAt(), task.getCompletedAt());
    }
}
