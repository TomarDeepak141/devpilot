package com.devpilot.execution.runner;

import com.devpilot.execution.dto.ExecutionResult;
import com.devpilot.execution.dto.SandboxExecutionRequest;

public interface SandboxRunner {
    ExecutionResult execute(SandboxExecutionRequest request, String githubAccessToken);
    void cancel(java.util.UUID executionId);
}
