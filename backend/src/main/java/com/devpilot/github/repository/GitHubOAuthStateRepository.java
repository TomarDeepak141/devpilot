package com.devpilot.github.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.devpilot.github.entity.GitHubOAuthState;

public interface GitHubOAuthStateRepository extends JpaRepository<GitHubOAuthState, UUID> {
    Optional<GitHubOAuthState> findByStateHash(String stateHash);
}
