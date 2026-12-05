package com.devpilot.agent.patch;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.devpilot.github.entity.GitHubConnection;
import com.devpilot.github.entity.WorkspaceRepository;
import com.devpilot.github.repository.GitHubConnectionRepository;
import com.devpilot.github.repository.WorkspaceRepositoryRepository;
import com.devpilot.github.service.GitHubTokenCipher;
import com.devpilot.intelligence.entity.RepositoryAnalysis;
import com.devpilot.intelligence.entity.RepositoryFile;
import com.devpilot.intelligence.repository.RepositoryAnalysisRepository;
import com.devpilot.intelligence.repository.RepositoryFileRepository;
import com.devpilot.task.entity.CodingTask;
import com.devpilot.task.planning.TaskPlan;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RepositoryContextService {
    private static final int MAX_FILES = 18;
    private static final int MAX_FILE_BYTES = 18_000;
    private static final int MAX_CONTEXT_CHARS = 120_000;
    private final WorkspaceRepositoryRepository repositoryRepository;
    private final GitHubConnectionRepository connectionRepository;
    private final RepositoryAnalysisRepository analysisRepository;
    private final RepositoryFileRepository fileRepository;
    private final GitHubTokenCipher tokenCipher;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public RepositoryContextService(WorkspaceRepositoryRepository repositoryRepository,
            GitHubConnectionRepository connectionRepository,
            RepositoryAnalysisRepository analysisRepository,
            RepositoryFileRepository fileRepository, GitHubTokenCipher tokenCipher,
            RestClient.Builder builder, ObjectMapper objectMapper) {
        this.repositoryRepository = repositoryRepository;
        this.connectionRepository = connectionRepository;
        this.analysisRepository = analysisRepository;
        this.fileRepository = fileRepository;
        this.tokenCipher = tokenCipher;
        this.restClient = builder.build();
        this.objectMapper = objectMapper;
    }

    public Context load(CodingTask task) {
        WorkspaceRepository repository = repositoryRepository.findById(task.getWorkspaceRepositoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Connected repository not found."));
        RepositoryAnalysis analysis = analysisRepository.findByWorkspaceRepositoryId(repository.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "Index the repository first."));
        GitHubConnection connection = connectionRepository.findByUserId(task.getCreatedBy())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "The task creator must reconnect GitHub."));
        String token = tokenCipher.decrypt(connection.getEncryptedAccessToken());
        String[] parts = repository.getFullName().split("/", 2);
        String commitUrl = "https://api.github.com/repos/" + parts[0] + "/" + parts[1]
                + "/commits/" + org.springframework.web.util.UriUtils.encodePathSegment(
                        repository.getDefaultBranch(), StandardCharsets.UTF_8);
        var head = restClient.get().uri(commitUrl).headers(headers -> {
            headers.setBearerAuth(token);
            headers.set("X-GitHub-Api-Version", "2022-11-28");
        }).accept(MediaType.APPLICATION_JSON).retrieve().body(java.util.Map.class);
        if (head == null || head.get("sha") == null || !(head.get("commit") instanceof java.util.Map<?, ?> commit)
                || !(commit.get("tree") instanceof java.util.Map<?, ?> tree)
                || !analysis.getCommitSha().equals(tree.get("sha"))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Repository changed after indexing. Re-index it before generating a patch.");
        }
        String baseCommitSha = head.get("sha").toString();
        List<RepositoryFile> indexed = fileRepository.findTop200ByWorkspaceRepositoryIdOrderByPathAsc(repository.getId());
        List<String> likelyPaths = likelyPaths(task);
        List<RepositoryFile> selected = indexed.stream()
                .filter(file -> file.getBlobSha() != null && file.getSizeBytes() <= MAX_FILE_BYTES)
                .sorted(Comparator.<RepositoryFile>comparingInt(file -> score(file, task, likelyPaths)).reversed()
                        .thenComparing(RepositoryFile::getPath))
                .limit(MAX_FILES).toList();
        List<SourceFileContext> sources = new ArrayList<>();
        for (RepositoryFile file : selected) {
            try {
                String url = "https://api.github.com/repos/" + parts[0] + "/" + parts[1]
                        + "/git/blobs/" + file.getBlobSha();
                var blob = restClient.get().uri(url)
                        .headers(headers -> {
                            headers.setBearerAuth(token);
                            headers.set("X-GitHub-Api-Version", "2022-11-28");
                        }).accept(MediaType.APPLICATION_JSON).retrieve().body(java.util.Map.class);
                if (blob == null || !"base64".equals(blob.get("encoding")) || blob.get("content") == null) continue;
                String encoded = blob.get("content").toString().replaceAll("\\s", "");
                byte[] bytes = Base64.getDecoder().decode(encoded);
                if (bytes.length > MAX_FILE_BYTES) continue;
                String content = new String(bytes, StandardCharsets.UTF_8);
                if (content.indexOf('\0') >= 0) continue;
                if (sources.stream().mapToInt(item -> item.content().length()).sum() + content.length() > MAX_CONTEXT_CHARS) break;
                sources.add(new SourceFileContext(file.getPath(), file.getLanguage(), content));
            } catch (Exception ignored) {
                // One unreadable or binary file should not prevent context from other files.
            }
        }
        if (sources.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED,
                    "No readable source files were found. Re-index the repository and retry.");
        }
        return new Context(repository, baseCommitSha, analysis.getSummary(), sources);
    }

    private List<String> likelyPaths(CodingTask task) {
        try {
            TaskPlan plan = objectMapper.readValue(task.getPlanJson(), TaskPlan.class);
            return plan.likelyRelevantFiles() == null ? List.of() : plan.likelyRelevantFiles();
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private int score(RepositoryFile file, CodingTask task, List<String> likelyPaths) {
        String path = file.getPath().toLowerCase(Locale.ROOT);
        int score = likelyPaths.stream().anyMatch(p -> p.equalsIgnoreCase(file.getPath())) ? 100 : 0;
        String words = (task.getTitle() + " " + task.getDescription()).toLowerCase(Locale.ROOT);
        for (String token : words.split("[^a-z0-9]+")) {
            if (token.length() >= 4 && path.contains(token)) score += 4;
        }
        if (path.contains("test") || path.contains("spec")) score += 2;
        if (path.endsWith(".md") || path.endsWith(".lock") || path.contains("/target/")) score -= 5;
        return score;
    }

    public record Context(WorkspaceRepository repository, String baseCommitSha,
                          String summary, List<SourceFileContext> files) {}
}
