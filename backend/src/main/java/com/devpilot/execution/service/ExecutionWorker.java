package com.devpilot.execution.service;

import java.util.List;
import com.devpilot.agent.patch.GeneratedPatch;
import com.devpilot.agent.patch.PatchGenerationProvider;
import com.devpilot.agent.patch.RepositoryContextService;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.devpilot.execution.dto.ExecutionResult;
import com.devpilot.execution.dto.SandboxExecutionRequest;
import com.devpilot.execution.entity.ExecutionJob;
import com.devpilot.execution.entity.ExecutionStatus;
import com.devpilot.execution.event.ExecutionRequestedEvent;
import com.devpilot.execution.repository.ExecutionJobRepository;
import com.devpilot.execution.runner.SandboxRunner;
import com.devpilot.github.entity.GitHubConnection;
import com.devpilot.github.entity.WorkspaceRepository;
import com.devpilot.github.repository.GitHubConnectionRepository;
import com.devpilot.github.repository.WorkspaceRepositoryRepository;
import com.devpilot.github.service.GitHubTokenCipher;
import com.devpilot.intelligence.entity.RepositoryAnalysis;
import com.devpilot.intelligence.repository.RepositoryAnalysisRepository;
import com.devpilot.task.entity.CodingTask;
import com.devpilot.task.entity.TaskEvent;
import com.devpilot.task.entity.TaskStatus;
import com.devpilot.task.repository.CodingTaskRepository;
import com.devpilot.task.repository.TaskEventRepository;

import org.springframework.scheduling.annotation.Async;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ExecutionWorker {
    private final ExecutionJobRepository executionRepository;
    private final CodingTaskRepository taskRepository;
    private final TaskEventRepository eventRepository;
    private final WorkspaceRepositoryRepository workspaceRepositoryRepository;
    private final RepositoryAnalysisRepository analysisRepository;
    private final GitHubConnectionRepository connectionRepository;
    private final GitHubTokenCipher tokenCipher;
    private final SandboxRunner sandboxRunner;
    private final ObjectMapper objectMapper;
    private final PatchGenerationProvider patchProvider;
    private final RepositoryContextService repositoryContextService;
    private final boolean executionEnabled;

    public ExecutionWorker(ExecutionJobRepository executionRepository,
            CodingTaskRepository taskRepository, TaskEventRepository eventRepository,
            WorkspaceRepositoryRepository workspaceRepositoryRepository,
            RepositoryAnalysisRepository analysisRepository,
            GitHubConnectionRepository connectionRepository,
            GitHubTokenCipher tokenCipher, SandboxRunner sandboxRunner,
            ObjectMapper objectMapper, PatchGenerationProvider patchProvider,
            RepositoryContextService repositoryContextService,
            @Value("${app.execution.enabled:true}") boolean executionEnabled) {
        this.executionRepository = executionRepository;
        this.taskRepository = taskRepository;
        this.eventRepository = eventRepository;
        this.workspaceRepositoryRepository = workspaceRepositoryRepository;
        this.analysisRepository = analysisRepository;
        this.connectionRepository = connectionRepository;
        this.tokenCipher = tokenCipher;
        this.sandboxRunner = sandboxRunner;
        this.objectMapper = objectMapper;
        this.patchProvider = patchProvider;
        this.repositoryContextService = repositoryContextService;
        this.executionEnabled = executionEnabled;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onExecutionRequested(ExecutionRequestedEvent event) {
        if (!executionEnabled) return;
        ExecutionJob job = executionRepository.findById(event.executionId()).orElse(null);
        if (job == null || job.getStatus() != ExecutionStatus.QUEUED) return;
        CodingTask task = taskRepository.findById(job.getTaskId()).orElse(null);
        if (task == null || task.getStatus() != TaskStatus.IN_PROGRESS) return;

        try {
            WorkspaceRepository repository = workspaceRepositoryRepository.findById(task.getWorkspaceRepositoryId())
                    .orElseThrow(() -> new IllegalStateException("Connected repository no longer exists."));
            RepositoryAnalysis analysis = analysisRepository.findByWorkspaceRepositoryId(repository.getId())
                    .orElseThrow(() -> new IllegalStateException("Repository analysis is missing."));
            GitHubConnection connection = connectionRepository.findByUserId(task.getCreatedBy())
                    .orElseThrow(() -> new IllegalStateException("The task creator's GitHub connection is missing."));
            String accessToken = tokenCipher.decrypt(connection.getEncryptedAccessToken());

            RepositoryContextService.Context context = repositoryContextService.load(task);
            GeneratedPatch patch = patchProvider.generate(task, context.summary(),
                    task.getPlanJson(), context.files());
            String patchJson = objectMapper.writeValueAsString(patch.files());
            String proposedBranch = "devpilot/task-" + task.getId();
            job.attachPatch(patchJson, patch.summary(), context.baseCommitSha(), proposedBranch);
            executionRepository.save(job);

            List<String> buildCommands = parseCommands(analysis.getBuildCommandsJson());
            List<String> testCommands = parseCommands(analysis.getTestCommandsJson());
            SandboxExecutionRequest request = new SandboxExecutionRequest(job.getId(), task.getId(),
                    repository.getFullName(), repository.getDefaultBranch(), context.baseCommitSha(), task.getTitle(),
                    task.getDescription(), task.getPlanJson(), buildCommands, testCommands,
                    900, 1024, 1, patch.files());

            job = executionRepository.findById(job.getId()).orElse(job);
            task = taskRepository.findById(task.getId()).orElse(task);
            if (job.getStatus() != ExecutionStatus.QUEUED || task.getStatus() != TaskStatus.IN_PROGRESS) return;
            job.start(job.getId().toString());
            executionRepository.save(job);
            eventRepository.save(new TaskEvent(task.getId(), "EXECUTION_STARTED",
                    "Isolated execution worker started the job.", null));

            // The GitHub token is sent only in a TLS-protected request header and is never persisted in the job.
            ExecutionResult result = sandboxRunner.execute(request, accessToken);
            job = executionRepository.findById(job.getId()).orElse(job);
            if (job.getStatus() != ExecutionStatus.RUNNING) return;
            ExecutionStatus status = result.timedOut() ? ExecutionStatus.TIMED_OUT
                    : (result.exitCode() != null && result.exitCode() == 0
                    ? ExecutionStatus.SUCCEEDED : ExecutionStatus.FAILED);
            job.finish(status, result.stdout(), result.stderr(), result.exitCode(),
                    result.timedOut(), result.durationMs(), result.failureReason());
            job.setPatchDiff(result.patchDiff());
            executionRepository.save(job);

            if (task.getStatus() == TaskStatus.IN_PROGRESS) {
                boolean patchValidated = status == ExecutionStatus.SUCCEEDED
                        && result.failureReason() == null && result.patchDiff() != null
                        && !result.patchDiff().isBlank();
                if (patchValidated) {
                    task.requireReview();
                    taskRepository.save(task);
                    String metadata = objectMapper.writeValueAsString(java.util.Map.of(
                            "executionId", job.getId().toString(),
                            "patchSummary", patch.summary(),
                            "proposedBranch", proposedBranch,
                            "baseCommitSha", context.baseCommitSha()));
                    eventRepository.save(new TaskEvent(task.getId(), "REVIEW_REQUIRED",
                            "AI-generated patch passed the configured validation commands and is ready for review.",
                            metadata));
                } else {
                    String eventType = status == ExecutionStatus.SUCCEEDED
                            ? "PATCH_VALIDATION_SKIPPED" : "PATCH_VALIDATION_FAILED";
                    String message = status == ExecutionStatus.SUCCEEDED
                            ? "No supported validation command was detected; the generated patch was not approved for review."
                            : "Generated patch validation failed. The task remains in progress.";
                    eventRepository.save(new TaskEvent(task.getId(), eventType, message, null));
                }
            }
        } catch (Exception exception) {
            job = executionRepository.findById(job.getId()).orElse(job);
            if (job.getStatus() == ExecutionStatus.QUEUED || job.getStatus() == ExecutionStatus.RUNNING) {
                job.finish(ExecutionStatus.FAILED, null, null, null, false, null,
                        safeMessage(exception));
                executionRepository.save(job);
            }
            if (job.getStatus() != ExecutionStatus.CANCELLED) {
                eventRepository.save(new TaskEvent(task.getId(), "EXECUTION_FAILED",
                        "Isolated execution could not be completed.", null));
            }
        }
    }

    private List<String> parseCommands(String json) {
        try {
            return json == null ? List.of() : objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null ? exception.getClass().getSimpleName()
                : message.substring(0, Math.min(message.length(), 500));
    }
}
