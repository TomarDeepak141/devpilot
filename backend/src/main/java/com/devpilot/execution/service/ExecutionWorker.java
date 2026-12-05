package com.devpilot.execution.service;

import java.util.List;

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

    public ExecutionWorker(ExecutionJobRepository executionRepository,
            CodingTaskRepository taskRepository, TaskEventRepository eventRepository,
            WorkspaceRepositoryRepository workspaceRepositoryRepository,
            RepositoryAnalysisRepository analysisRepository,
            GitHubConnectionRepository connectionRepository,
            GitHubTokenCipher tokenCipher, SandboxRunner sandboxRunner,
            ObjectMapper objectMapper) {
        this.executionRepository = executionRepository;
        this.taskRepository = taskRepository;
        this.eventRepository = eventRepository;
        this.workspaceRepositoryRepository = workspaceRepositoryRepository;
        this.analysisRepository = analysisRepository;
        this.connectionRepository = connectionRepository;
        this.tokenCipher = tokenCipher;
        this.sandboxRunner = sandboxRunner;
        this.objectMapper = objectMapper;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onExecutionRequested(ExecutionRequestedEvent event) {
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

            List<String> buildCommands = parseCommands(analysis.getBuildCommandsJson());
            List<String> testCommands = parseCommands(analysis.getTestCommandsJson());
            SandboxExecutionRequest request = new SandboxExecutionRequest(job.getId(), task.getId(),
                    repository.getFullName(), repository.getDefaultBranch(), task.getTitle(),
                    task.getDescription(), task.getPlanJson(), buildCommands, testCommands,
                    900, 1024, 1);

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
            executionRepository.save(job);

            if (task.getStatus() == TaskStatus.IN_PROGRESS) {
                boolean validationPassed = status == ExecutionStatus.SUCCEEDED
                        && result.failureReason() == null;
                String eventType = validationPassed ? "BASELINE_VALIDATION_PASSED"
                        : (status == ExecutionStatus.SUCCEEDED ? "BASELINE_VALIDATION_SKIPPED"
                        : "BASELINE_VALIDATION_FAILED");
                String message = validationPassed
                        ? "Repository baseline checks completed. No task patch has been generated yet."
                        : (status == ExecutionStatus.SUCCEEDED
                        ? "No supported validation command was detected; checks were skipped."
                        : "Repository baseline checks failed. The task remains open for investigation.");
                eventRepository.save(new TaskEvent(task.getId(), eventType, message, null));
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
