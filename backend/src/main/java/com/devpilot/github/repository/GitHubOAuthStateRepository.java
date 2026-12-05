package com.devpilot.github.repository;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.devpilot.github.entity.GitHubOAuthState;

public interface GitHubOAuthStateRepository extends JpaRepository<GitHubOAuthState, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from GitHubOAuthState s where s.stateHash = :stateHash")
    Optional<GitHubOAuthState> findByStateHashForUpdate(@Param("stateHash") String stateHash);
}
