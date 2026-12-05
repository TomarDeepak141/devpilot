package com.devpilot.task.service;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.devpilot.github.entity.WorkspaceRepository;
import com.devpilot.execution.service.ExecutionService;
import com.devpilot.github.repository.WorkspaceRepositoryRepository;
import com.devpilot.intelligence.entity.RepositoryAnalysis;
import com.devpilot.intelligence.entity.RepositoryFile;
import com.devpilot.intelligence.repository.RepositoryAnalysisRepository;
import com.devpilot.intelligence.repository.RepositoryFileRepository;
import com.devpilot.task.dto.CreateTaskRequest;
import com.devpilot.task.dto.PullRequestResponse;
import com.devpilot.task.dto.TaskApprovalResponse;
import com.devpilot.task.dto.TaskEventResponse;
import com.devpilot.task.dto.TaskResponse;
import com.devpilot.task.entity.CodingTask;
import com.devpilot.task.entity.TaskEvent;
import com.devpilot.task.entity.TaskStatus;
import com.devpilot.workspace.entity.WorkspaceRole;
import com.devpilot.task.planning.TaskPlan;
import com.devpilot.task.planning.TaskPlanningProvider;
import com.devpilot.task.repository.CodingTaskRepository;
import com.devpilot.task.repository.TaskEventRepository;
import com.devpilot.task.repository.PullRequestRecordRepository;
import com.devpilot.workspace.repository.WorkspaceMembershipRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TaskService {
    private final CodingTaskRepository taskRepository;
    private final TaskEventRepository eventRepository;
    private final WorkspaceRepositoryRepository workspaceRepositoryRepository;
    private final WorkspaceMembershipRepository membershipRepository;
    private final RepositoryAnalysisRepository analysisRepository;
    private final RepositoryFileRepository fileRepository;
    private final TaskPlanningProvider planningProvider;
    private final ObjectMapper objectMapper;
    private final ExecutionService executionService;
    private final PullRequestPublishingService pullRequestPublishingService;
    private final PullRequestRecordRepository pullRequestRecordRepository;

    public TaskService(CodingTaskRepository taskRepository, TaskEventRepository eventRepository,
            WorkspaceRepositoryRepository workspaceRepositoryRepository,
            WorkspaceMembershipRepository membershipRepository,
            RepositoryAnalysisRepository analysisRepository,
            RepositoryFileRepository fileRepository,
            TaskPlanningProvider planningProvider, ObjectMapper objectMapper,
            ExecutionService executionService, PullRequestPublishingService pullRequestPublishingService,
            PullRequestRecordRepository pullRequestRecordRepository) {
        this.taskRepository = taskRepository;
        this.eventRepository = eventRepository;
        this.workspaceRepositoryRepository = workspaceRepositoryRepository;
        this.membershipRepository = membershipRepository;
        this.analysisRepository = analysisRepository;
        this.fileRepository = fileRepository;
        this.planningProvider = planningProvider;
        this.objectMapper = objectMapper;
        this.executionService = executionService;
        this.pullRequestPublishingService = pullRequestPublishingService;
        this.pullRequestRecordRepository = pullRequestRecordRepository;
    }

    @Transactional
    public TaskResponse create(UUID userId, UUID workspaceId, CreateTaskRequest request) {
        requireMember(userId, workspaceId);
        WorkspaceRepository repository = workspaceRepositoryRepository
                .findById(request.repositoryId())
                .filter(item -> item.getWorkspaceId().equals(workspaceId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repository not found in this workspace."));
        RepositoryAnalysis analysis = analysisRepository.findByWorkspaceRepositoryId(repository.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED,
                        "Index this repository before creating a coding task."));
        List<RepositoryFile> files = fileRepository
                .findTop200ByWorkspaceRepositoryIdOrderByPathAsc(repository.getId());

        CodingTask task = taskRepository.save(new CodingTask(workspaceId, repository.getId(),
                userId, request.title().trim(), request.description().trim()));
        addEvent(task, "TASK_CREATED", "Task created; preparing an implementation plan.", null);
        try {
            TaskPlan plan = planningProvider.createPlan(task, analysis, files);
            task.setPlan(objectMapper.writeValueAsString(plan));
            taskRepository.save(task);
            addEvent(task, "PLAN_READY", "A proposed task plan is ready for review.", null);
            return TaskResponse.from(task);
        } catch (JsonProcessingException | RuntimeException exception) {
            task.fail("Task planning failed: " + safeMessage(exception));
            taskRepository.save(task);
            addEvent(task, "TASK_FAILED", "Task planning failed.", null);
            return TaskResponse.from(task);
        }
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> list(UUID userId, UUID workspaceId) {
        requireMember(userId, workspaceId);
        return taskRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(workspaceId)
                .stream().map(TaskResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<PullRequestResponse> pullRequests(UUID userId, UUID workspaceId) {
        requireMember(userId, workspaceId);
        List<UUID> taskIds = taskRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(workspaceId)
                .stream().map(CodingTask::getId).toList();
        if (taskIds.isEmpty()) return List.of();
        return pullRequestRecordRepository.findAllByTaskIdInOrderByCreatedAtDesc(taskIds)
                .stream().map(PullRequestResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public TaskResponse get(UUID userId, UUID workspaceId, UUID taskId) {
        return TaskResponse.from(requireTask(userId, workspaceId, taskId));
    }

    @Transactional(readOnly = true)
    public List<TaskEventResponse> events(UUID userId, UUID workspaceId, UUID taskId) {
        CodingTask task = requireTask(userId, workspaceId, taskId);
        return eventRepository.findAllByTaskIdOrderByCreatedAtAsc(task.getId())
                .stream().map(TaskEventResponse::from).toList();
    }

    @Transactional
    public TaskResponse start(UUID userId, UUID workspaceId, UUID taskId) {
        CodingTask task = requireTask(userId, workspaceId, taskId);
        try {
            task.start();
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
        taskRepository.save(task);
        addEvent(task, "TASK_STARTED", "Task marked in progress; isolated execution is being queued.", null);
        executionService.submit(userId, workspaceId, taskId);
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse cancel(UUID userId, UUID workspaceId, UUID taskId) {
        CodingTask task = requireTask(userId, workspaceId, taskId);
        try {
            task.cancel();
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
        taskRepository.save(task);
        executionService.cancelActive(taskId);
        addEvent(task, "TASK_CANCELLED", "Task cancelled by a workspace member; active sandbox jobs were signalled to stop.", null);
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskApprovalResponse approve(UUID userId, UUID workspaceId, UUID taskId) {
        CodingTask task = requireTask(userId, workspaceId, taskId);
        if (!task.getCreatedBy().equals(userId)) {
            var membership = membershipRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found."));
            if (membership.getRole() != WorkspaceRole.OWNER && membership.getRole() != WorkspaceRole.ADMIN) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only the task creator or a workspace administrator can approve and publish changes.");
            }
        }
        if (task.getStatus() != TaskStatus.REVIEW_REQUIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only tasks with a completed proposal awaiting review can be approved.");
        }
        PullRequestResponse pullRequest = pullRequestPublishingService.publish(task);
        task.complete();
        taskRepository.save(task);
        addEvent(task, "TASK_APPROVED", "User approved the validated changes; a GitHub pull request was created.",
                "{\"pullRequestNumber\":" + pullRequest.number() + ",\"pullRequestUrl\":\"" + pullRequest.url() + "\"}");
        return new TaskApprovalResponse(TaskResponse.from(task), pullRequest);
    }

    /**
     * Called by the future execution engine after a patch and validation report are ready.
     */
    @Transactional
    public TaskResponse markReviewRequired(UUID taskId, String reviewMetadataJson) {
        CodingTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found."));
        try {
            task.requireReview();
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
        }
        taskRepository.save(task);
        addEvent(task, "REVIEW_REQUIRED", "A proposed patch is ready for human review.", reviewMetadataJson);
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse markFailed(UUID taskId, String reason) {
        CodingTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found."));
        task.fail(reason == null ? "Execution failed." : reason.substring(0, Math.min(reason.length(), 4000)));
        taskRepository.save(task);
        addEvent(task, "TASK_FAILED", "Task execution failed.", null);
        return TaskResponse.from(task);
    }

    private CodingTask requireTask(UUID userId, UUID workspaceId, UUID taskId) {
        requireMember(userId, workspaceId);
        return taskRepository.findByIdAndWorkspaceId(taskId, workspaceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found."));
    }

    private void requireMember(UUID userId, UUID workspaceId) {
        if (!membershipRepository.existsByWorkspaceIdAndUserId(workspaceId, userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found.");
        }
    }

    private void addEvent(CodingTask task, String type, String message, String metadata) {
        eventRepository.save(new TaskEvent(task.getId(), type, message, metadata));
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null ? exception.getClass().getSimpleName()
                : message.substring(0, Math.min(message.length(), 500));
    }
}
