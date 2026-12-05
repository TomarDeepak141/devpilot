package com.devpilot.execution.dto;

public record ExecutionResult(
        String runnerReference,
        Integer exitCode,
        boolean timedOut,
        long durationMs,
        String stdout,
        String stderr,
        String failureReason,
        String patchDiff
) {}
