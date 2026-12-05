package com.devpilot.github.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "github_connections")
public class GitHubConnection {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @Column(name = "github_user_id", nullable = false, unique = true)
    private Long githubUserId;

    @Column(name = "github_login", nullable = false, length = 100)
    private String githubLogin;

    @Column(name = "github_name", length = 200)
    private String githubName;

    @Column(name = "encrypted_access_token", nullable = false, columnDefinition = "text")
    private String encryptedAccessToken;

    @Column(name = "token_expires_at")
    private Instant tokenExpiresAt;

    @Column(nullable = false, length = 500)
    private String scopes;

    @Column(name = "connected_at", nullable = false, updatable = false)
    private Instant connectedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected GitHubConnection() {}

    public GitHubConnection(UUID userId, Long githubUserId, String githubLogin, String githubName,
                            String encryptedAccessToken, Instant tokenExpiresAt, String scopes) {
        this.userId = userId;
        this.githubUserId = githubUserId;
        this.githubLogin = githubLogin;
        this.githubName = githubName;
        this.encryptedAccessToken = encryptedAccessToken;
        this.tokenExpiresAt = tokenExpiresAt;
        this.scopes = scopes;
    }

    @PrePersist void onCreate() { Instant now = Instant.now(); connectedAt = now; updatedAt = now; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public Long getGithubUserId() { return githubUserId; }
    public String getGithubLogin() { return githubLogin; }
    public String getGithubName() { return githubName; }
    public String getEncryptedAccessToken() { return encryptedAccessToken; }
    public Instant getTokenExpiresAt() { return tokenExpiresAt; }
    public String getScopes() { return scopes; }
    public Instant getConnectedAt() { return connectedAt; }
}
