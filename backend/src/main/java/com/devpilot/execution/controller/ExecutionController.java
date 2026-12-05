package com.devpilot.execution.controller;

import java.util.List;
import java.util.UUID;

import com.devpilot.execution.dto.ExecutionJobResponse;
import com.devpilot.execution.service.ExecutionService;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/executions")
public class ExecutionController {
    private final ExecutionService executionService;

    public ExecutionController(ExecutionService executionService) {
        this.executionService = executionService;
    }

    @PostMapping
    public ExecutionJobResponse retry(@PathVariable UUID workspaceId,
            @PathVariable UUID taskId, Authentication authentication) {
        return executionService.submit(currentUserId(authentication), workspaceId, taskId);
    }

    @GetMapping
    public List<ExecutionJobResponse> list(@PathVariable UUID workspaceId,
            @PathVariable UUID taskId, Authentication authentication) {
        return executionService.list(currentUserId(authentication), workspaceId, taskId);
    }

    @GetMapping("/{executionId}")
    public ExecutionJobResponse get(@PathVariable UUID workspaceId, @PathVariable UUID taskId,
            @PathVariable UUID executionId, Authentication authentication) {
        return executionService.get(currentUserId(authentication), workspaceId, taskId,
                executionId);
    }

    private UUID currentUserId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
