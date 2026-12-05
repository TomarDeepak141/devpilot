package com.devpilot.execution.dto;

import java.time.Instant;
import java.util.UUID;

import com.devpilot.execution.entity.ExecutionJob;
import com.devpilot.execution.entity.ExecutionStatus;

public record ExecutionJobResponse(
        UUID id, UUID taskId, ExecutionStatus status, String runnerReference,
        String buildCommand, String testCommand, String stdout, String stderr,
        String patchSummary, String patchDiff, String baseCommitSha, String proposedBranch,
        Integer exitCode, boolean timedOut, Long durationMs, String failureReason,
        Instant createdAt, Instant startedAt, Instant completedAt
) {
    public static ExecutionJobResponse from(ExecutionJob job) {
        return new ExecutionJobResponse(job.getId(), job.getTaskId(), job.getStatus(),
                job.getRunnerReference(), job.getBuildCommand(), job.getTestCommand(),
                job.getStdout(), job.getStderr(), job.getPatchSummary(), job.getPatchDiff(),
                job.getBaseCommitSha(), job.getProposedBranch(), job.getExitCode(), job.isTimedOut(),
                job.getDurationMs(), job.getFailureReason(), job.getCreatedAt(),
                job.getStartedAt(), job.getCompletedAt());
    }
}
