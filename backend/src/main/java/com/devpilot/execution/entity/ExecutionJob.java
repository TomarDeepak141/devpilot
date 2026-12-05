package com.devpilot.execution.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.*;

@Entity
@Table(name = "execution_jobs")
public class ExecutionJob {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "task_id", nullable = false)
    private UUID taskId;

    @Version
    @Column(nullable = false)
    private long version;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExecutionStatus status;

    @Column(name = "runner_reference", length = 200)
    private String runnerReference;

    @Column(name = "build_command", columnDefinition = "text")
    private String buildCommand;

    @Column(name = "test_command", columnDefinition = "text")
    private String testCommand;

    @Column(columnDefinition = "text")
    private String stdout;

    @Column(columnDefinition = "text")
    private String stderr;

    @Column(name = "exit_code")
    private Integer exitCode;

    @Column(name = "timed_out", nullable = false)
    private boolean timedOut;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "failure_reason", columnDefinition = "text")
    private String failureReason;

    @Column(name = "patch_json", columnDefinition = "text")
    private String patchJson;

    @Column(name = "patch_diff", columnDefinition = "text")
    private String patchDiff;

    @Column(name = "patch_summary", columnDefinition = "text")
    private String patchSummary;

    @Column(name = "base_commit_sha", length = 64)
    private String baseCommitSha;

    @Column(name = "proposed_branch", length = 200)
    private String proposedBranch;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected ExecutionJob() {}

    public ExecutionJob(UUID taskId, String buildCommand, String testCommand) {
        this.taskId = taskId;
        this.buildCommand = buildCommand;
        this.testCommand = testCommand;
        this.status = ExecutionStatus.QUEUED;
        this.createdAt = Instant.now();
    }

    public void attachPatch(String patchJson, String patchSummary, String baseCommitSha, String proposedBranch) {
        this.patchJson = limit(patchJson, 2_000_000);
        this.patchSummary = limit(patchSummary, 4_000);
        this.baseCommitSha = baseCommitSha;
        this.proposedBranch = proposedBranch;
    }

    public void setPatchDiff(String patchDiff) { this.patchDiff = limit(patchDiff, 500_000); }

    public void start(String runnerReference) {
        if (status != ExecutionStatus.QUEUED) throw new IllegalStateException("Execution is not queued.");
        status = ExecutionStatus.RUNNING;
        this.runnerReference = runnerReference;
        startedAt = Instant.now();
    }

    public void finish(ExecutionStatus status, String stdout, String stderr, Integer exitCode,
                       boolean timedOut, Long durationMs, String failureReason) {
        if (this.status != ExecutionStatus.RUNNING && this.status != ExecutionStatus.QUEUED)
            throw new IllegalStateException("Execution is already terminal.");
        if (status != ExecutionStatus.SUCCEEDED && status != ExecutionStatus.FAILED
                && status != ExecutionStatus.TIMED_OUT && status != ExecutionStatus.CANCELLED)
            throw new IllegalArgumentException("Invalid terminal execution status.");
        this.status = status;
        this.stdout = limit(stdout, 200_000);
        this.stderr = limit(stderr, 200_000);
        this.exitCode = exitCode;
        this.timedOut = timedOut;
        this.durationMs = durationMs;
        this.failureReason = limit(failureReason, 4_000);
        this.completedAt = Instant.now();
    }

    private String limit(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max) + "\n[truncated]";
    }

    public UUID getId() { return id; }
    public UUID getTaskId() { return taskId; }
    public ExecutionStatus getStatus() { return status; }
    public String getRunnerReference() { return runnerReference; }
    public String getBuildCommand() { return buildCommand; }
    public String getTestCommand() { return testCommand; }
    public String getStdout() { return stdout; }
    public String getStderr() { return stderr; }
    public Integer getExitCode() { return exitCode; }
    public boolean isTimedOut() { return timedOut; }
    public Long getDurationMs() { return durationMs; }
    public String getFailureReason() { return failureReason; }
    public String getPatchJson() { return patchJson; }
    public String getPatchDiff() { return patchDiff; }
    public String getPatchSummary() { return patchSummary; }
    public String getBaseCommitSha() { return baseCommitSha; }
    public String getProposedBranch() { return proposedBranch; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
