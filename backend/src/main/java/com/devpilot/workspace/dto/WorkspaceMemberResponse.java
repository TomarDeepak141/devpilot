package com.devpilot.workspace.dto;

import java.time.Instant;
import java.util.UUID;

import com.devpilot.identity.entity.User;
import com.devpilot.workspace.entity.WorkspaceMembership;
import com.devpilot.workspace.entity.WorkspaceRole;

public record WorkspaceMemberResponse(
        UUID userId,
        String email,
        String displayName,
        WorkspaceRole role,
        Instant joinedAt
) {
    public static WorkspaceMemberResponse from(WorkspaceMembership membership, User user) {
        return new WorkspaceMemberResponse(user.getId(), user.getEmail(), user.getDisplayName(),
                membership.getRole(), membership.getJoinedAt());
    }
}
