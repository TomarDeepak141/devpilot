package com.devpilot.task.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devpilot.agent.patch.GeneratedPatch;
import com.devpilot.agent.patch.PatchFile;
import com.devpilot.execution.entity.ExecutionJob;
import com.devpilot.execution.entity.ExecutionStatus;
import com.devpilot.execution.repository.ExecutionJobRepository;
import com.devpilot.github.entity.GitHubConnection;
import com.devpilot.github.entity.WorkspaceRepository;
import com.devpilot.github.repository.GitHubConnectionRepository;
import com.devpilot.github.repository.WorkspaceRepositoryRepository;
import com.devpilot.github.service.GitHubTokenCipher;
import com.devpilot.task.dto.PullRequestResponse;
import com.devpilot.task.entity.CodingTask;
import com.devpilot.task.entity.PullRequestRecord;
import com.devpilot.task.repository.PullRequestRecordRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PullRequestPublishingService {
    private static final String API = "https://api.github.com";
    private final ExecutionJobRepository executionRepository;
    private final WorkspaceRepositoryRepository workspaceRepository;
    private final GitHubConnectionRepository connectionRepository;
    private final PullRequestRecordRepository pullRequestRepository;
    private final GitHubTokenCipher tokenCipher;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public PullRequestPublishingService(ExecutionJobRepository executionRepository,
            WorkspaceRepositoryRepository workspaceRepository,
            GitHubConnectionRepository connectionRepository,
            PullRequestRecordRepository pullRequestRepository,
            GitHubTokenCipher tokenCipher, ObjectMapper objectMapper,
            RestClient.Builder restClientBuilder) {
        this.executionRepository = executionRepository;
        this.workspaceRepository = workspaceRepository;
        this.connectionRepository = connectionRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.tokenCipher = tokenCipher;
        this.objectMapper = objectMapper;
        this.restClient = restClientBuilder.build();
    }

    @Transactional
    public PullRequestResponse publish(CodingTask task) {
        var existing = pullRequestRepository.findByTaskId(task.getId());
        if (existing.isPresent()) return PullRequestResponse.from(existing.get());

        ExecutionJob job = executionRepository.findAllByTaskIdOrderByCreatedAtDesc(task.getId())
                .stream().filter(item -> item.getStatus() == ExecutionStatus.SUCCEEDED
                        && item.getPatchJson() != null && item.getBaseCommitSha() != null)
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.PRECONDITION_FAILED,
                        "A successfully validated patch is required before publishing."));
        WorkspaceRepository repository = workspaceRepository.findById(task.getWorkspaceRepositoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Connected repository not found."));
        GitHubConnection connection = connectionRepository.findByUserId(task.getCreatedBy())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED,
                        "The task creator must reconnect their GitHub account before publishing."));
        String token = tokenCipher.decrypt(connection.getEncryptedAccessToken());

        GeneratedPatch patch;
        try {
            patch = objectMapper.readValue(job.getPatchJson(), GeneratedPatch.class);
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Stored patch could not be read.");
        }
        if (patch.files() == null || patch.files().isEmpty() || patch.files().size() > 30) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED, "The validated patch has no publishable files.");
        }

        String fullName = repository.getFullName();
        String branch = job.getProposedBranch() == null || job.getProposedBranch().isBlank()
                ? "devpilot/task-" + task.getId() : job.getProposedBranch();
        String[] names = fullName.split("/", 2);
        if (names.length != 2) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Connected repository name is invalid.");
        String owner = names[0];
        String repo = names[1];

        Map<?, ?> baseCommit = get(token, "/repos/" + owner + "/" + repo + "/git/commits/" + job.getBaseCommitSha());
        Object baseTreeValue = ((Map<?, ?>) baseCommit.get("tree")).get("sha");
        if (baseTreeValue == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub did not return the base tree.");

        String existingBranchSha = existingBranchSha(token, owner, repo, branch);
        String headSha;
        if (existingBranchSha != null) {
            Map<?, ?> existingCommit = get(token, "/repos/" + owner + "/" + repo + "/git/commits/" + existingBranchSha);
            List<?> parents = (List<?>) existingCommit.get("parents");
            boolean basedOnExpectedCommit = parents != null && parents.stream()
                    .filter(Map.class::isInstance).map(Map.class::cast)
                    .anyMatch(parent -> job.getBaseCommitSha().equals(parent.get("sha")));
            if (!basedOnExpectedCommit) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The proposed branch already exists but is not based on the validated commit.");
            }
            headSha = existingBranchSha;
        } else {
            List<Map<String, Object>> treeEntries = new ArrayList<>();
            int totalBytes = 0;
            for (PatchFile file : patch.files()) {
                validatePath(file);
                totalBytes += file.content().getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                if (totalBytes > 1_000_000) {
                    throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED, "Patch exceeds the 1 MB publishing limit.");
                }
                Map<?, ?> blob = post(token, "/repos/" + owner + "/" + repo + "/git/blobs",
                        Map.of("content", file.content(), "encoding", "utf-8"));
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("path", file.path());
                entry.put("mode", "100644");
                entry.put("type", "blob");
                entry.put("sha", blob.get("sha"));
                treeEntries.add(entry);
            }

            Map<?, ?> tree = post(token, "/repos/" + owner + "/" + repo + "/git/trees",
                    Map.of("base_tree", baseTreeValue.toString(), "tree", treeEntries));
            Map<?, ?> commit = post(token, "/repos/" + owner + "/" + repo + "/git/commits",
                    Map.of("message", "DevPilot: " + safeTitle(task.getTitle()),
                            "tree", tree.get("sha"), "parents", List.of(job.getBaseCommitSha())));
            headSha = String.valueOf(commit.get("sha"));
            createOrVerifyBranch(token, owner, repo, branch, headSha);
        }

        PullRequestSnapshot snapshot = findOpenPullRequest(token, owner, repo, branch, repository.getDefaultBranch());
        if (snapshot == null) {
            Map<?, ?> pr = post(token, "/repos/" + owner + "/" + repo + "/pulls",
                    Map.of("title", "DevPilot: " + safeTitle(task.getTitle()),
                            "head", branch,
                            "base", repository.getDefaultBranch(),
                            "body", buildBody(task, patch, job.getBaseCommitSha(), headSha),
                            "maintainer_can_modify", true));
            snapshot = new PullRequestSnapshot(((Number) pr.get("number")).longValue(),
                    String.valueOf(pr.get("html_url")), String.valueOf(pr.get("state")));
        }
        PullRequestRecord saved = pullRequestRepository.save(new PullRequestRecord(task.getId(),
                repository.getGithubRepositoryId(), fullName, snapshot.number(), snapshot.url(),
                branch, repository.getDefaultBranch(), headSha, snapshot.state()));
        return PullRequestResponse.from(saved);
    }

    private String existingBranchSha(String token, String owner, String repo, String branch) {
        String encodedRef = org.springframework.web.util.UriUtils.encodePathSegment(
                "heads/" + branch, java.nio.charset.StandardCharsets.UTF_8);
        try {
            Map<?, ?> ref = get(token, "/repos/" + owner + "/" + repo + "/git/ref/" + encodedRef);
            return String.valueOf(((Map<?, ?>) ref.get("object")).get("sha"));
        } catch (org.springframework.web.client.RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) return null;
            throw exception;
        }
    }

    private void createOrVerifyBranch(String token, String owner, String repo, String branch, String commitSha) {
        try {
            post(token, "/repos/" + owner + "/" + repo + "/git/refs",
                    Map.of("ref", "refs/heads/" + branch, "sha", commitSha));
        } catch (org.springframework.web.client.RestClientResponseException exception) {
            if (exception.getStatusCode().value() != 422) throw exception;
            Map<?, ?> ref = get(token, "/repos/" + owner + "/" + repo + "/git/ref/heads/" + branch);
            Object existingSha = ((Map<?, ?>) ref.get("object")).get("sha");
            if (!commitSha.equals(existingSha)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The proposed branch already exists with different contents; refusing to overwrite it.");
            }
        }
    }

    private PullRequestSnapshot findOpenPullRequest(String token, String owner, String repo,
            String branch, String base) {
        List<?> prs = restClient.get().uri(API + "/repos/" + owner + "/" + repo
                        + "/pulls?state=open&head=" + owner + ":" + branch + "&base=" + base)
                .headers(h -> headers(h, token)).accept(MediaType.APPLICATION_JSON)
                .retrieve().body(List.class);
        if (prs == null) return null;
        for (Object item : prs) {
            if (item instanceof Map<?, ?> pr) {
                return new PullRequestSnapshot(((Number) pr.get("number")).longValue(),
                        String.valueOf(pr.get("html_url")), String.valueOf(pr.get("state")));
            }
        }
        return null;
    }

    private Map<?, ?> get(String token, String path) {
        Map<?, ?> value = restClient.get().uri(API + path).headers(h -> headers(h, token))
                .accept(MediaType.APPLICATION_JSON).retrieve().body(Map.class);
        if (value == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an empty response.");
        return value;
    }

    private Map<?, ?> post(String token, String path, Object body) {
        Map<?, ?> value = restClient.post().uri(API + path).headers(h -> headers(h, token))
                .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .body(body).retrieve().body(Map.class);
        if (value == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an empty response.");
        return value;
    }

    private void headers(org.springframework.http.HttpHeaders headers, String token) {
        headers.setBearerAuth(token);
        headers.set("X-GitHub-Api-Version", "2022-11-28");
    }

    private void validatePath(PatchFile file) {
        if (file == null || file.path() == null || file.content() == null || file.path().isBlank()
                || file.path().startsWith("/") || file.path().contains("\\")
                || java.util.Arrays.stream(file.path().split("/")).anyMatch(part -> part.isBlank()
                        || part.equals(".") || part.equals(".."))) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED, "Patch contains an unsafe file path.");
        }
    }

    private String safeTitle(String title) {
        return title == null ? "Code changes" : title.replaceAll("[\\r\\n]+", " ").trim();
    }

    private String buildBody(CodingTask task, GeneratedPatch patch, String baseSha, String headSha) {
        String summary = patch.summary() == null ? "Validated changes generated by DevPilot." : patch.summary();
        return "## DevPilot proposal\n\n" + summary
                + "\n\n**Task:** " + task.getTitle()
                + "\n\n**Validation:** passed in the isolated execution worker"
                + "\n\n**Base commit:** `" + baseSha + "`"
                + "\n\n**Head commit:** `" + headSha + "`"
                + "\n\nPlease review the diff and run any repository-specific checks before merging.";
    }

    private record PullRequestSnapshot(Long number, String url, String state) {}
}
