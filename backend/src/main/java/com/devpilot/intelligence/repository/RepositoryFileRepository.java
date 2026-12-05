package com.devpilot.intelligence.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.devpilot.intelligence.entity.RepositoryFile;

public interface RepositoryFileRepository extends JpaRepository<RepositoryFile, UUID> {
    void deleteAllByWorkspaceRepositoryId(UUID workspaceRepositoryId);
    List<RepositoryFile> findTop200ByWorkspaceRepositoryIdOrderByPathAsc(UUID workspaceRepositoryId);
    List<RepositoryFile> findByWorkspaceRepositoryIdAndPathContainingIgnoreCaseOrderByPathAsc(
            UUID workspaceRepositoryId, String path);
}
