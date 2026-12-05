package com.devpilot.github.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.devpilot.github.entity.WorkspaceRepository;

public interface WorkspaceRepositoryRepository extends JpaRepository<WorkspaceRepository, UUID> {
    List<WorkspaceRepository> findAllByWorkspaceIdOrderByConnectedAtDesc(UUID workspaceId);
    Optional<WorkspaceRepository> findByWorkspaceIdAndGithubRepositoryId(UUID workspaceId, Long githubRepositoryId);
}
