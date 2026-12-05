package com.devpilot.task.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "pull_requests")
public class PullRequestRecord {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "task_id", nullable = false, unique = true)
    private UUID taskId;

    @Column(name = "github_repository_id", nullable = false)
    private Long githubRepositoryId;

    @Column(name = "repository_full_name", nullable = false, length = 200)
    private String repositoryFullName;

    @Column(name = "pull_request_number", nullable = false)
    private Long pullRequestNumber;

    @Column(name = "html_url", nullable = false, length = 500)
    private String htmlUrl;

    @Column(name = "branch_name", nullable = false, length = 200)
    private String branchName;

    @Column(name = "base_branch", nullable = false, length = 200)
    private String baseBranch;

    @Column(name = "head_commit_sha", nullable = false, length = 64)
    private String headCommitSha;

    @Column(nullable = false, length = 30)
    private String state;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PullRequestRecord() {}

    public PullRequestRecord(UUID taskId, Long githubRepositoryId, String repositoryFullName,
            Long pullRequestNumber, String htmlUrl, String branchName, String baseBranch,
            String headCommitSha, String state) {
        this.taskId = taskId;
        this.githubRepositoryId = githubRepositoryId;
        this.repositoryFullName = repositoryFullName;
        this.pullRequestNumber = pullRequestNumber;
        this.htmlUrl = htmlUrl;
        this.branchName = branchName;
        this.baseBranch = baseBranch;
        this.headCommitSha = headCommitSha;
        this.state = state;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getTaskId() { return taskId; }
    public Long getGithubRepositoryId() { return githubRepositoryId; }
    public String getRepositoryFullName() { return repositoryFullName; }
    public Long getPullRequestNumber() { return pullRequestNumber; }
    public String getHtmlUrl() { return htmlUrl; }
    public String getBranchName() { return branchName; }
    public String getBaseBranch() { return baseBranch; }
    public String getHeadCommitSha() { return headCommitSha; }
    public String getState() { return state; }
    public Instant getCreatedAt() { return createdAt; }
}
