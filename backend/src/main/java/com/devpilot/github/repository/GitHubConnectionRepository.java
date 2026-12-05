package com.devpilot.github.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.devpilot.github.entity.GitHubConnection;

public interface GitHubConnectionRepository extends JpaRepository<GitHubConnection, UUID> {
    Optional<GitHubConnection> findByUserId(UUID userId);
    Optional<GitHubConnection> findByGithubUserId(Long githubUserId);
    void deleteByUserId(UUID userId);
}
