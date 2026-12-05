package com.devpilot.intelligence.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "repository_analyses")
public class RepositoryAnalysis {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workspace_repository_id", nullable = false, unique = true)
    private UUID workspaceRepositoryId;

    @Column(name = "commit_sha", nullable = false, length = 64)
    private String commitSha;

    @Column(nullable = false, columnDefinition = "text")
    private String summary;

    @Column(name = "languages_json", nullable = false, columnDefinition = "jsonb")
    private String languagesJson;

    @Column(name = "frameworks_json", nullable = false, columnDefinition = "jsonb")
    private String frameworksJson;

    @Column(name = "build_commands_json", nullable = false, columnDefinition = "jsonb")
    private String buildCommandsJson;

    @Column(name = "test_commands_json", nullable = false, columnDefinition = "jsonb")
    private String testCommandsJson;

    @Column(name = "file_count", nullable = false)
    private int fileCount;

    @Column(name = "indexed_file_count", nullable = false)
    private int indexedFileCount;

    @Column(nullable = false)
    private boolean truncated;

    @Column(name = "indexed_at", nullable = false)
    private Instant indexedAt;

    protected RepositoryAnalysis() {}

    public RepositoryAnalysis(UUID workspaceRepositoryId, String commitSha, String summary,
            String languagesJson, String frameworksJson, String buildCommandsJson,
            String testCommandsJson, int fileCount, int indexedFileCount, boolean truncated) {
        this.workspaceRepositoryId = workspaceRepositoryId;
        this.commitSha = commitSha;
        this.summary = summary;
        this.languagesJson = languagesJson;
        this.frameworksJson = frameworksJson;
        this.buildCommandsJson = buildCommandsJson;
        this.testCommandsJson = testCommandsJson;
        this.fileCount = fileCount;
        this.indexedFileCount = indexedFileCount;
        this.truncated = truncated;
        this.indexedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getWorkspaceRepositoryId() { return workspaceRepositoryId; }
    public String getCommitSha() { return commitSha; }
    public String getSummary() { return summary; }
    public String getLanguagesJson() { return languagesJson; }
    public String getFrameworksJson() { return frameworksJson; }
    public String getBuildCommandsJson() { return buildCommandsJson; }
    public String getTestCommandsJson() { return testCommandsJson; }
    public int getFileCount() { return fileCount; }
    public int getIndexedFileCount() { return indexedFileCount; }
    public boolean isTruncated() { return truncated; }
    public Instant getIndexedAt() { return indexedAt; }
}
