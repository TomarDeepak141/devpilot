package com.devpilot.intelligence.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.devpilot.intelligence.entity.RepositoryAnalysis;

public interface RepositoryAnalysisRepository extends JpaRepository<RepositoryAnalysis, UUID> {
    Optional<RepositoryAnalysis> findByWorkspaceRepositoryId(UUID workspaceRepositoryId);
}
