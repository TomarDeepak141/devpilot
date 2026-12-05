package com.devpilot.execution.dto;

import java.util.List;
import java.util.UUID;

public record SandboxExecutionRequest(
        UUID executionId,
        UUID taskId,
        String repositoryFullName,
        String defaultBranch,
        String taskTitle,
        String taskDescription,
        String planJson,
        List<String> buildCommands,
        List<String> testCommands,
        int timeoutSeconds,
        long memoryLimitMb,
        int cpuLimit
) {}
