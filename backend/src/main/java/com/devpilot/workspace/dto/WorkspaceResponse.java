package com.devpilot.workspace.dto;

import java.time.Instant;
import java.util.UUID;

import com.devpilot.workspace.entity.Workspace;

public record WorkspaceResponse(
        UUID id,
        String name,
        String slug,
        UUID createdBy,
        Instant createdAt,
        Instant updatedAt
) {
    public static WorkspaceResponse from(Workspace workspace) {
        return new WorkspaceResponse(workspace.getId(), workspace.getName(), workspace.getSlug(),
                workspace.getCreatedBy(), workspace.getCreatedAt(), workspace.getUpdatedAt());
    }
}
