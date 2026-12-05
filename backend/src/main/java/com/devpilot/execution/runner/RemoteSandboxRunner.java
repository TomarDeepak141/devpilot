package com.devpilot.execution.runner;

import com.devpilot.execution.dto.ExecutionResult;
import com.devpilot.execution.dto.SandboxExecutionRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Component
public class RemoteSandboxRunner implements SandboxRunner {
    private final RestClient restClient;
    private final String runnerUrl;
    private final String runnerToken;

    public RemoteSandboxRunner(RestClient.Builder builder,
            @Value("${app.execution.runner-url:}") String runnerUrl,
            @Value("${app.execution.runner-token:}") String runnerToken) {
        this.restClient = builder.build();
        this.runnerUrl = runnerUrl;
        this.runnerToken = runnerToken;
    }

    @Override
    public void cancel(java.util.UUID executionId) {
        if (runnerUrl.isBlank() || runnerToken.isBlank()) return;
        validateRunnerUrl();
        restClient.delete()
                .uri(runnerUrl.replaceAll("/+$", "") + "/v1/executions/" + executionId)
                .headers(headers -> headers.setBearerAuth(runnerToken))
                .retrieve().toBodilessEntity();
    }

    private void validateRunnerUrl() {
        if (!runnerUrl.startsWith("https://") && !runnerUrl.startsWith("http://localhost")
                && !runnerUrl.startsWith("http://127.0.0.1")
                && !runnerUrl.startsWith("http://execution-worker")) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The execution worker URL must use HTTPS outside localhost.");
        }
    }

    @Override
    public ExecutionResult execute(SandboxExecutionRequest request, String githubAccessToken) {
        if (runnerUrl.isBlank() || runnerToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The isolated execution worker is not configured. Set DEVPILOT_RUNNER_URL and DEVPILOT_RUNNER_TOKEN.");
        }
        validateRunnerUrl();
        try {
            ExecutionResult result = restClient.post()
                    .uri(runnerUrl.replaceAll("/+$", "") + "/v1/executions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        headers.setBearerAuth(runnerToken);
                        headers.set("X-GitHub-Access-Token", githubAccessToken);
                    })
                    .body(request)
                    .retrieve()
                    .body(ExecutionResult.class);
            if (result == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Execution worker returned an empty result.");
            }
            return result;
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Could not obtain an execution result from the isolated worker.", exception);
        }
    }
}
