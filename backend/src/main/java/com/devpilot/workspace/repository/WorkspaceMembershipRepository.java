package com.devpilot.workspace.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.devpilot.workspace.entity.WorkspaceMembership;

public interface WorkspaceMembershipRepository extends JpaRepository<WorkspaceMembership, UUID> {
    List<WorkspaceMembership> findAllByUserIdOrderByJoinedAtAsc(UUID userId);
    List<WorkspaceMembership> findAllByWorkspaceIdOrderByJoinedAtAsc(UUID workspaceId);
    Optional<WorkspaceMembership> findByWorkspaceIdAndUserId(UUID workspaceId, UUID userId);
    boolean existsByWorkspaceIdAndUserId(UUID workspaceId, UUID userId);
    long countByWorkspaceIdAndRole(UUID workspaceId, com.devpilot.workspace.entity.WorkspaceRole role);
}
