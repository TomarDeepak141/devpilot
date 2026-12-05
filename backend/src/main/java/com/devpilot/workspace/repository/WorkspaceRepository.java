package com.devpilot.workspace.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.devpilot.workspace.entity.Workspace;

public interface WorkspaceRepository extends JpaRepository<Workspace, UUID> {
    boolean existsBySlug(String slug);
    Optional<Workspace> findByIdAndIdIn(UUID id, java.util.Collection<UUID> ids);
}
