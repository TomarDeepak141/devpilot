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
@Table(name = "repository_files")
public class RepositoryFile {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workspace_repository_id", nullable = false)
    private UUID workspaceRepositoryId;

    @Column(nullable = false, length = 1000)
    private String path;

    @Column(name = "blob_sha", length = 64)
    private String blobSha;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(length = 30)
    private String extension;

    @Column(length = 80)
    private String language;

    @Column(name = "indexed_at", nullable = false)
    private Instant indexedAt;

    protected RepositoryFile() {}

    public RepositoryFile(UUID workspaceRepositoryId, String path, String blobSha,
                          long sizeBytes, String extension, String language) {
        this.workspaceRepositoryId = workspaceRepositoryId;
        this.path = path;
        this.blobSha = blobSha;
        this.sizeBytes = sizeBytes;
        this.extension = extension;
        this.language = language;
        this.indexedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getWorkspaceRepositoryId() { return workspaceRepositoryId; }
    public String getPath() { return path; }
    public String getBlobSha() { return blobSha; }
    public long getSizeBytes() { return sizeBytes; }
    public String getExtension() { return extension; }
    public String getLanguage() { return language; }
    public Instant getIndexedAt() { return indexedAt; }
}
