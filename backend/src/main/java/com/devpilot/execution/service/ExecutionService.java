package com.devpilot.execution.service;

import java.util.List;
import java.util.UUID;

import com.devpilot.execution.dto.ExecutionJobResponse;
import com.devpilot.execution.entity.ExecutionJob;
import com.devpilot.execution.event.ExecutionRequestedEvent;
import com.devpilot.execution.repository.ExecutionJobRepository;
import com.devpilot.task.entity.CodingTask;
import com.devpilot.task.entity.TaskEvent;
import com.devpilot.task.repository.CodingTaskRepository;
import com.devpilot.task.repository.TaskEventRepository;
import com.devpilot.workspace.repository.WorkspaceMembershipRepository;

import org.springframework.context.ApplicationEventPublisher;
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

    public ExecutionService(ExecutionJobRepository executionRepository,
            CodingTaskRepository taskRepository, TaskEventRepository taskEventRepository,
            WorkspaceMembershipRepository membershipRepository,
            ApplicationEventPublisher eventPublisher) {
        this.executionRepository = executionRepository;
        this.taskRepository = taskRepository;
        this.taskEventRepository = taskEventRepository;
        this.membershipRepository = membershipRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ExecutionJobResponse submit(UUID userId, UUID workspaceId, UUID taskId,
            String buildCommand, String testCommand) {
        if (!membershipRepository.existsByWorkspaceIdAndUserId(workspaceId, userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found.");
        }
        CodingTask task = taskRepository.findByIdAndWorkspaceId(taskId, workspaceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found."));
        if (task.getStatus() != com.devpilot.task.entity.TaskStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Start the task before submitting execution.");
        }
        ExecutionJob job = executionRepository.save(new ExecutionJob(taskId, buildCommand, testCommand));
        taskEventRepository.save(new TaskEvent(taskId, "EXECUTION_QUEUED",
                "Execution job queued for isolated sandbox processing.", null));
        eventPublisher.publishEvent(new ExecutionRequestedEvent(job.getId()));
        return ExecutionJobResponse.from(job);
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

    private void requireTaskAccess(UUID userId, UUID workspaceId, UUID taskId) {
        if (!membershipRepository.existsByWorkspaceIdAndUserId(workspaceId, userId)
                || taskRepository.findByIdAndWorkspaceId(taskId, workspaceId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found.");
        }
    }
}
