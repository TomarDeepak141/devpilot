package com.devpilot.task.controller;

import java.util.List;
import java.util.UUID;

import com.devpilot.task.dto.CreateTaskRequest;
import com.devpilot.task.dto.TaskEventResponse;
import com.devpilot.task.dto.TaskApprovalResponse;
import com.devpilot.task.dto.TaskResponse;
import com.devpilot.task.dto.PullRequestResponse;
import com.devpilot.task.service.TaskService;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/tasks")
public class TaskController {
    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @PostMapping
    public TaskResponse create(@PathVariable UUID workspaceId,
            @Valid @RequestBody CreateTaskRequest request, Authentication authentication) {
        return taskService.create(currentUserId(authentication), workspaceId, request);
    }

    @GetMapping("/pull-requests")
    public List<PullRequestResponse> pullRequests(@PathVariable UUID workspaceId, Authentication authentication) {
        return taskService.pullRequests(currentUserId(authentication), workspaceId);
    }

    @GetMapping
    public List<TaskResponse> list(@PathVariable UUID workspaceId, Authentication authentication) {
        return taskService.list(currentUserId(authentication), workspaceId);
    }

    @GetMapping("/{taskId}")
    public TaskResponse get(@PathVariable UUID workspaceId, @PathVariable UUID taskId,
            Authentication authentication) {
        return taskService.get(currentUserId(authentication), workspaceId, taskId);
    }

    @GetMapping("/{taskId}/events")
    public List<TaskEventResponse> events(@PathVariable UUID workspaceId, @PathVariable UUID taskId,
            Authentication authentication) {
        return taskService.events(currentUserId(authentication), workspaceId, taskId);
    }

    @PostMapping("/{taskId}/start")
    public TaskResponse start(@PathVariable UUID workspaceId, @PathVariable UUID taskId,
            Authentication authentication) {
        return taskService.start(currentUserId(authentication), workspaceId, taskId);
    }

    @PostMapping("/{taskId}/cancel")
    public TaskResponse cancel(@PathVariable UUID workspaceId, @PathVariable UUID taskId,
            Authentication authentication) {
        return taskService.cancel(currentUserId(authentication), workspaceId, taskId);
    }

    @PostMapping("/{taskId}/approve")
    public TaskApprovalResponse approve(@PathVariable UUID workspaceId, @PathVariable UUID taskId,
            Authentication authentication) {
        return taskService.approve(currentUserId(authentication), workspaceId, taskId);
    }

    private UUID currentUserId(Authentication authentication) {
        return (UUID) authentication.getPrincipal();
    }
}
