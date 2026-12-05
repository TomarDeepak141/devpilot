package com.devpilot.github.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "github_oauth_states")
public class GitHubOAuthState {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "user_id", nullable = false)
    private UUID userId;
    @Column(name = "state_hash", nullable = false, unique = true, length = 64)
    private String stateHash;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(name = "consumed_at")
    private Instant consumedAt;
    protected GitHubOAuthState() {}
    public GitHubOAuthState(UUID userId, String stateHash, Instant expiresAt) {
        this.userId = userId; this.stateHash = stateHash; this.expiresAt = expiresAt;
    }
    public UUID getUserId() { return userId; }
    public String getStateHash() { return stateHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConsumedAt() { return consumedAt; }
    public void consume() { consumedAt = Instant.now(); }
}
