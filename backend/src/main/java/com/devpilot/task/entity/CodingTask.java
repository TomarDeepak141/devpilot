package com.devpilot.task.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "coding_tasks")
public class CodingTask {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "workspace_repository_id", nullable = false)
    private UUID workspaceRepositoryId;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TaskStatus status;

    @Column(name = "plan_json", columnDefinition = "text")
    private String planJson;

    @Column(name = "failure_reason", columnDefinition = "text")
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected CodingTask() {}

    public CodingTask(UUID workspaceId, UUID workspaceRepositoryId, UUID createdBy,
                      String title, String description) {
        this.workspaceId = workspaceId;
        this.workspaceRepositoryId = workspaceRepositoryId;
        this.createdBy = createdBy;
        this.title = title;
        this.description = description;
        this.status = TaskStatus.PLANNING;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    public void setPlan(String planJson) { this.planJson = planJson; this.status = TaskStatus.PENDING; }
    public void start() {
        if (status != TaskStatus.PENDING) throw new IllegalStateException("Only pending tasks can be started.");
        status = TaskStatus.IN_PROGRESS;
        startedAt = Instant.now();
    }
    public void requireReview() {
        if (status != TaskStatus.IN_PROGRESS) throw new IllegalStateException("Only running tasks can require review.");
        status = TaskStatus.REVIEW_REQUIRED;
    }
    public void complete() {
        if (status != TaskStatus.REVIEW_REQUIRED) throw new IllegalStateException("Only tasks awaiting review can be completed.");
        status = TaskStatus.COMPLETED;
        completedAt = Instant.now();
    }
    public void fail(String reason) {
        if (status == TaskStatus.COMPLETED || status == TaskStatus.CANCELLED) throw new IllegalStateException("Task is terminal.");
        status = TaskStatus.FAILED;
        failureReason = reason;
        completedAt = Instant.now();
    }
    public void cancel() {
        if (status == TaskStatus.COMPLETED || status == TaskStatus.FAILED || status == TaskStatus.CANCELLED)
            throw new IllegalStateException("Task is already terminal.");
        status = TaskStatus.CANCELLED;
        completedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getWorkspaceId() { return workspaceId; }
    public UUID getWorkspaceRepositoryId() { return workspaceRepositoryId; }
    public UUID getCreatedBy() { return createdBy; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public TaskStatus getStatus() { return status; }
    public String getPlanJson() { return planJson; }
    public String getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
