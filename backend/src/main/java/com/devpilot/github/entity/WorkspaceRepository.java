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
@Table(name = "workspace_repositories")
public class WorkspaceRepository {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;
    @Column(name = "github_repository_id", nullable = false)
    private Long githubRepositoryId;
    @Column(name = "full_name", nullable = false, length = 200)
    private String fullName;
    @Column(name = "html_url", nullable = false, length = 500)
    private String htmlUrl;
    @Column(name = "default_branch", nullable = false, length = 200)
    private String defaultBranch;
    @Column(name = "is_private", nullable = false)
    private boolean privateRepository;
    @Column(name = "connected_by", nullable = false)
    private UUID connectedBy;
    @Column(name = "connected_at", nullable = false, updatable = false)
    private Instant connectedAt;
    protected WorkspaceRepository() {}
    public WorkspaceRepository(UUID workspaceId, Long githubRepositoryId, String fullName,
                               String htmlUrl, String defaultBranch, boolean privateRepository, UUID connectedBy) {
        this.workspaceId = workspaceId; this.githubRepositoryId = githubRepositoryId;
        this.fullName = fullName; this.htmlUrl = htmlUrl; this.defaultBranch = defaultBranch;
        this.privateRepository = privateRepository; this.connectedBy = connectedBy;
        this.connectedAt = Instant.now();
    }
    public UUID getId() { return id; }
    public UUID getWorkspaceId() { return workspaceId; }
    public Long getGithubRepositoryId() { return githubRepositoryId; }
    public String getFullName() { return fullName; }
    public String getHtmlUrl() { return htmlUrl; }
    public String getDefaultBranch() { return defaultBranch; }
    public boolean isPrivateRepository() { return privateRepository; }
    public UUID getConnectedBy() { return connectedBy; }
    public Instant getConnectedAt() { return connectedAt; }
}
