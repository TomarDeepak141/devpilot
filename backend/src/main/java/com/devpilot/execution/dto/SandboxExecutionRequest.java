package com.devpilot.execution.dto;

import java.util.List;
import java.util.UUID;
import com.devpilot.agent.patch.PatchFile;

public record SandboxExecutionRequest(
        UUID executionId,
        UUID taskId,
        String repositoryFullName,
        String defaultBranch,
        String baseCommitSha,
        String taskTitle,
        String taskDescription,
        String planJson,
        List<String> buildCommands,
        List<String> testCommands,
        int timeoutSeconds,
        long memoryLimitMb,
        int cpuLimit,
        List<PatchFile> patchFiles
) {}
