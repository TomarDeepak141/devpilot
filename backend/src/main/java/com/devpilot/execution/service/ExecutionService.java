package com.devpilot.execution.service;

import java.util.List;
import java.util.UUID;

import com.devpilot.execution.dto.ExecutionJobResponse;
import com.devpilot.execution.entity.ExecutionJob;
import com.devpilot.execution.event.ExecutionRequestedEvent;
import com.devpilot.execution.repository.ExecutionJobRepository;
import com.devpilot.execution.entity.ExecutionStatus;
import com.devpilot.execution.runner.SandboxRunner;
import com.devpilot.github.repository.WorkspaceRepositoryRepository;
import com.devpilot.intelligence.entity.RepositoryAnalysis;
import com.devpilot.intelligence.repository.RepositoryAnalysisRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.devpilot.task.entity.CodingTask;
import com.devpilot.task.entity.TaskEvent;
import com.devpilot.task.repository.CodingTaskRepository;
import com.devpilot.task.repository.TaskEventRepository;
import com.devpilot.workspace.repository.WorkspaceMembershipRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExecutionService {
    private final ExecutionJobRepository executionRepository;
    private final CodingTaskRepository taskRepository;
    private final TaskEventRepository taskEventRepository;
    private final WorkspaceMembershipRepository membershipRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final WorkspaceRepositoryRepository workspaceRepositoryRepository;
    private final RepositoryAnalysisRepository analysisRepository;
    private final ObjectMapper objectMapper;
    private final SandboxRunner sandboxRunner;
    private final boolean executionEnabled;

    public ExecutionService(ExecutionJobRepository executionRepository,
            CodingTaskRepository taskRepository, TaskEventRepository taskEventRepository,
            WorkspaceMembershipRepository membershipRepository,
            ApplicationEventPublisher eventPublisher,
            WorkspaceRepositoryRepository workspaceRepositoryRepository,
            RepositoryAnalysisRepository analysisRepository,
            ObjectMapper objectMapper, SandboxRunner sandboxRunner,
            @Value("${app.execution.enabled:true}") boolean executionEnabled) {
        this.executionRepository = executionRepository;
        this.taskRepository = taskRepository;
        this.taskEventRepository = taskEventRepository;
        this.membershipRepository = membershipRepository;
        this.eventPublisher = eventPublisher;
        this.workspaceRepositoryRepository = workspaceRepositoryRepository;
        this.analysisRepository = analysisRepository;
        this.objectMapper = objectMapper;
        this.sandboxRunner = sandboxRunner;
        this.executionEnabled = executionEnabled;
    }

    @Transactional
    public ExecutionJobResponse submit(UUID userId, UUID workspaceId, UUID taskId) {
        if (!executionEnabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Code execution is disabled for this deployment.");
        }
        if (!membershipRepository.existsByWorkspaceIdAndUserId(workspaceId, userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found.");
        }
        CodingTask task = taskRepository.findByIdAndWorkspaceId(taskId, workspaceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found."));
        if (task.getStatus() != com.devpilot.task.entity.TaskStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Task must be in progress before submitting execution.");
        }
        boolean alreadyRunning = executionRepository.findAllByTaskIdOrderByCreatedAtDesc(taskId).stream()
                .anyMatch(job -> job.getStatus() == ExecutionStatus.QUEUED
                        || job.getStatus() == ExecutionStatus.RUNNING);
        if (alreadyRunning) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An execution is already active for this task.");
        }
        var repository = workspaceRepositoryRepository.findById(task.getWorkspaceRepositoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repository not found."));
        RepositoryAnalysis analysis = analysisRepository.findByWorkspaceRepositoryId(repository.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "Index the repository before execution."));
        List<String> buildCommands = parseCommands(analysis.getBuildCommandsJson());
        List<String> testCommands = parseCommands(analysis.getTestCommandsJson());
        String buildCommand = buildCommands.isEmpty() ? null : buildCommands.get(0);
        String testCommand = testCommands.isEmpty() ? null : testCommands.get(0);
        ExecutionJob job = executionRepository.save(new ExecutionJob(taskId, buildCommand, testCommand));
        taskEventRepository.save(new TaskEvent(taskId, "EXECUTION_QUEUED",
                "Execution job queued for isolated sandbox processing.", null));
        eventPublisher.publishEvent(new ExecutionRequestedEvent(job.getId()));
        return ExecutionJobResponse.from(job);
    }

    @Transactional
    public void cancelActive(UUID taskId) {
        for (ExecutionJob job : executionRepository.findAllByTaskIdOrderByCreatedAtDesc(taskId)) {
            if (job.getStatus() == ExecutionStatus.QUEUED || job.getStatus() == ExecutionStatus.RUNNING) {
                try {
                    sandboxRunner.cancel(job.getId());
                } catch (Exception ignored) {
                    // Task cancellation is still persisted; worker-side timeout remains the fallback.
                }
                job.finish(ExecutionStatus.CANCELLED, null, null, null, false, null,
                        "Cancelled by workspace member.");
                executionRepository.save(job);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<ExecutionJobResponse> list(UUID userId, UUID workspaceId, UUID taskId) {
        requireTaskAccess(userId, workspaceId, taskId);
        return executionRepository.findAllByTaskIdOrderByCreatedAtDesc(taskId)
                .stream().map(ExecutionJobResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ExecutionJobResponse get(UUID userId, UUID workspaceId, UUID taskId, UUID executionId) {
        requireTaskAccess(userId, workspaceId, taskId);
        return executionRepository.findByIdAndTaskId(executionId, taskId)
                .map(ExecutionJobResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Execution not found."));
    }

    private List<String> parseCommands(String json) {
        try {
            return json == null ? List.of() : objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private void requireTaskAccess(UUID userId, UUID workspaceId, UUID taskId) {
        if (!membershipRepository.existsByWorkspaceIdAndUserId(workspaceId, userId)
                || taskRepository.findByIdAndWorkspaceId(taskId, workspaceId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found.");
        }
    }
}
