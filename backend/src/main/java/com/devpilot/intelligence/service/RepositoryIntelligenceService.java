package com.devpilot.intelligence.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.devpilot.github.entity.GitHubConnection;
import com.devpilot.github.entity.WorkspaceRepository;
import com.devpilot.github.repository.GitHubConnectionRepository;
import com.devpilot.github.repository.WorkspaceRepositoryRepository;
import com.devpilot.github.service.GitHubTokenCipher;
import com.devpilot.intelligence.dto.RepositoryAnalysisResponse;
import com.devpilot.intelligence.dto.RepositoryFileResponse;
import com.devpilot.intelligence.entity.RepositoryAnalysis;
import com.devpilot.intelligence.entity.RepositoryFile;
import com.devpilot.intelligence.repository.RepositoryAnalysisRepository;
import com.devpilot.intelligence.repository.RepositoryFileRepository;
import com.devpilot.workspace.repository.WorkspaceMembershipRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriUtils;

@Service
public class RepositoryIntelligenceService {
    private static final String GITHUB_API = "https://api.github.com";
    private static final int MAX_INDEXED_FILES = 10_000;

    private final WorkspaceRepositoryRepository workspaceRepositoryRepository;
    private final GitHubConnectionRepository connectionRepository;
    private final WorkspaceMembershipRepository membershipRepository;
    private final RepositoryAnalysisRepository analysisRepository;
    private final RepositoryFileRepository fileRepository;
    private final GitHubTokenCipher tokenCipher;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public RepositoryIntelligenceService(WorkspaceRepositoryRepository workspaceRepositoryRepository,
            GitHubConnectionRepository connectionRepository,
            WorkspaceMembershipRepository membershipRepository,
            RepositoryAnalysisRepository analysisRepository,
            RepositoryFileRepository fileRepository,
            GitHubTokenCipher tokenCipher,
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper) {
        this.workspaceRepositoryRepository = workspaceRepositoryRepository;
        this.connectionRepository = connectionRepository;
        this.membershipRepository = membershipRepository;
        this.analysisRepository = analysisRepository;
        this.fileRepository = fileRepository;
        this.tokenCipher = tokenCipher;
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
    }

    @Transactional
    public RepositoryAnalysisResponse index(UUID userId, UUID workspaceId, UUID repositoryId) {
        requireMember(userId, workspaceId);
        WorkspaceRepository repository = requireWorkspaceRepository(workspaceId, repositoryId);
        GitHubConnection connection = connectionRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED,
                        "Connect a GitHub account before indexing repositories."));
        String token = tokenCipher.decrypt(connection.getEncryptedAccessToken());

        String[] nameParts = repository.getFullName().split("/", 2);
        if (nameParts.length != 2) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Stored GitHub repository name is invalid.");
        }
        String branch = UriUtils.encodePathSegment(repository.getDefaultBranch(), StandardCharsets.UTF_8);
        String treeUrl = GITHUB_API + "/repos/" + nameParts[0] + "/" + nameParts[1]
                + "/git/trees/" + branch + "?recursive=1";
        Map<?, ?> treeResponse = githubGet(token, treeUrl);
        Object rawTree = treeResponse.get("tree");
        if (!(rawTree instanceof List<?> treeEntries)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an invalid repository tree.");
        }

        List<RepositoryFile> files = new ArrayList<>();
        Map<String, Integer> languageCounts = new LinkedHashMap<>();
        Set<String> paths = new LinkedHashSet<>();
        int totalFiles = 0;
        for (Object entry : treeEntries) {
            if (!(entry instanceof Map<?, ?> item) || !"blob".equals(item.get("type"))) continue;
            totalFiles++;
            if (files.size() >= MAX_INDEXED_FILES) continue;
            String filePath = item.get("path") == null ? "" : item.get("path").toString();
            if (filePath.isBlank() || filePath.length() > 1000 || !paths.add(filePath)) continue;
            String extension = extension(filePath);
            String language = languageFor(extension, filePath);
            if (language != null) languageCounts.merge(language, 1, Integer::sum);
            long size = item.get("size") instanceof Number n ? n.longValue() : 0L;
            String sha = item.get("sha") == null ? null : item.get("sha").toString();
            files.add(new RepositoryFile(repositoryId, filePath, sha, size, extension, language));
        }

        Map<String, Integer> sortedLanguages = new LinkedHashMap<>();
        languageCounts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(e -> sortedLanguages.put(e.getKey(), e.getValue()));
        List<String> frameworks = detectFrameworks(paths);
        List<String> buildCommands = detectBuildCommands(paths);
        List<String> testCommands = detectTestCommands(paths);
        String summary = buildSummary(repository.getFullName(), sortedLanguages, frameworks,
                totalFiles, Boolean.TRUE.equals(treeResponse.get("truncated")));
        boolean truncated = Boolean.TRUE.equals(treeResponse.get("truncated")) || totalFiles > MAX_INDEXED_FILES;
        String commitSha = treeResponse.get("sha") == null ? "" : treeResponse.get("sha").toString();

        fileRepository.deleteAllByWorkspaceRepositoryId(repositoryId);
        fileRepository.saveAll(files);
        RepositoryAnalysis analysis = analysisRepository.findByWorkspaceRepositoryId(repositoryId)
                .map(existing -> new RepositoryAnalysis(repositoryId, commitSha, summary,
                        toJson(sortedLanguages), toJson(frameworks), toJson(buildCommands),
                        toJson(testCommands), totalFiles, files.size(), truncated))
                .orElseGet(() -> new RepositoryAnalysis(repositoryId, commitSha, summary,
                        toJson(sortedLanguages), toJson(frameworks), toJson(buildCommands),
                        toJson(testCommands), totalFiles, files.size(), truncated));
        analysisRepository.findByWorkspaceRepositoryId(repositoryId).ifPresent(existing -> {
            analysisRepository.delete(existing);
            analysisRepository.flush();
        });
        return RepositoryAnalysisResponse.from(analysisRepository.save(analysis));
    }

    @Transactional(readOnly = true)
    public RepositoryAnalysisResponse getAnalysis(UUID userId, UUID workspaceId, UUID repositoryId) {
        requireMember(userId, workspaceId);
        requireWorkspaceRepository(workspaceId, repositoryId);
        return analysisRepository.findByWorkspaceRepositoryId(repositoryId)
                .map(RepositoryAnalysisResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repository has not been indexed yet."));
    }

    @Transactional(readOnly = true)
    public List<RepositoryFileResponse> listFiles(UUID userId, UUID workspaceId, UUID repositoryId, String query) {
        requireMember(userId, workspaceId);
        requireWorkspaceRepository(workspaceId, repositoryId);
        List<RepositoryFile> files = query == null || query.isBlank()
                ? fileRepository.findTop200ByWorkspaceRepositoryIdOrderByPathAsc(repositoryId)
                : fileRepository.findByWorkspaceRepositoryIdAndPathContainingIgnoreCaseOrderByPathAsc(repositoryId, query);
        return files.stream().limit(200).map(RepositoryFileResponse::from).toList();
    }

    private void requireMember(UUID userId, UUID workspaceId) {
        if (!membershipRepository.existsByWorkspaceIdAndUserId(workspaceId, userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace not found.");
        }
    }

    private WorkspaceRepository requireWorkspaceRepository(UUID workspaceId, UUID repositoryId) {
        return workspaceRepositoryRepository.findById(repositoryId)
                .filter(repository -> repository.getWorkspaceId().equals(workspaceId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repository not found in this workspace."));
    }

    private Map<?, ?> githubGet(String token, String url) {
        Map<?, ?> response = restClient.get().uri(url)
                .headers(headers -> {
                    headers.setBearerAuth(token);
                    headers.set("X-GitHub-Api-Version", "2022-11-28");
                })
                .accept(MediaType.APPLICATION_JSON).retrieve().body(Map.class);
        if (response == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GitHub returned an empty response.");
        }
        return response;
    }

    private String extension(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot <= 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String languageFor(String extension, String path) {
        return switch (extension) {
            case "java" -> "Java";
            case "kt", "kts" -> "Kotlin";
            case "js", "jsx", "mjs", "cjs" -> "JavaScript";
            case "ts", "tsx" -> "TypeScript";
            case "py", "pyi" -> "Python";
            case "go" -> "Go";
            case "rs" -> "Rust";
            case "cs" -> "C#";
            case "cpp", "cc", "cxx", "hpp", "h" -> "C++";
            case "c" -> "C";
            case "rb" -> "Ruby";
            case "php" -> "PHP";
            case "swift" -> "Swift";
            case "sql" -> "SQL";
            case "html", "htm" -> "HTML";
            case "css", "scss", "sass", "less" -> "CSS";
            case "sh", "bash" -> "Shell";
            case "yaml", "yml", "json", "toml", "xml", "md", "mdx" -> "Config/Documentation";
            default -> path.equals("Dockerfile") ? "Docker" : null;
        };
    }

    private List<String> detectFrameworks(Set<String> paths) {
        List<String> found = new ArrayList<>();
        if (paths.stream().anyMatch(p -> p.endsWith("pom.xml"))) found.add("Maven");
        if (paths.stream().anyMatch(p -> p.endsWith("build.gradle") || p.endsWith("build.gradle.kts"))) found.add("Gradle");
        if (paths.contains("package.json")) found.add("Node.js");
        if (paths.contains("next.config.js") || paths.contains("next.config.ts") || paths.contains("next.config.mjs")) found.add("Next.js");
        if (paths.contains("vite.config.ts") || paths.contains("vite.config.js")) found.add("Vite");
        if (paths.contains("angular.json")) found.add("Angular");
        if (paths.contains("requirements.txt") || paths.contains("pyproject.toml")) found.add("Python");
        if (paths.contains("manage.py")) found.add("Django");
        if (paths.contains("go.mod")) found.add("Go modules");
        if (paths.contains("Cargo.toml")) found.add("Rust/Cargo");
        if (paths.contains("Dockerfile") || paths.stream().anyMatch(p -> p.endsWith("/Dockerfile"))) found.add("Docker");
        if (paths.contains("docker-compose.yml") || paths.contains("compose.yaml") || paths.contains("compose.yml")) found.add("Docker Compose");
        if (paths.contains("pom.xml") && paths.stream().anyMatch(p -> p.contains("src/main/java/"))) found.add("Java backend");
        if (paths.contains("package.json") && (paths.contains("next.config.js") || paths.contains("next.config.ts") || paths.contains("next.config.mjs"))) found.add("Next.js application");
        return found;
    }

    private List<String> detectBuildCommands(Set<String> paths) {
        List<String> commands = new ArrayList<>();
        if (paths.contains("mvnw")) commands.add("./mvnw -DskipTests package");
        else if (paths.contains("pom.xml")) commands.add("mvn -DskipTests package");
        if (paths.contains("gradlew")) commands.add("./gradlew build");
        else if (paths.contains("build.gradle") || paths.contains("build.gradle.kts")) commands.add("gradle build");
        if (paths.contains("package.json")) commands.add("npm run build (if defined in package.json)");
        if (paths.contains("go.mod")) commands.add("go build ./...");
        if (paths.contains("Cargo.toml")) commands.add("cargo build");
        return commands;
    }

    private List<String> detectTestCommands(Set<String> paths) {
        List<String> commands = new ArrayList<>();
        if (paths.contains("mvnw")) commands.add("./mvnw test");
        else if (paths.contains("pom.xml")) commands.add("mvn test");
        if (paths.contains("gradlew")) commands.add("./gradlew test");
        else if (paths.contains("build.gradle") || paths.contains("build.gradle.kts")) commands.add("gradle test");
        if (paths.contains("package.json")) commands.add("npm test (if defined in package.json)");
        if (paths.contains("pytest.ini") || paths.contains("pyproject.toml") || paths.contains("tests")) commands.add("pytest");
        if (paths.contains("go.mod")) commands.add("go test ./...");
        if (paths.contains("Cargo.toml")) commands.add("cargo test");
        return commands;
    }

    private String buildSummary(String fullName, Map<String, Integer> languages, List<String> frameworks,
                                int fileCount, boolean treeTruncated) {
        String languageText = languages.isEmpty() ? "No recognized source/configuration languages" :
                languages.entrySet().stream().limit(5).map(e -> e.getKey() + " (" + e.getValue() + " files)")
                        .reduce((a, b) -> a + ", " + b).orElse("Unknown");
        String frameworkText = frameworks.isEmpty() ? "No framework markers detected" : String.join(", ", frameworks);
        return fullName + " contains " + fileCount + " tracked files. Primary file types: " + languageText
                + ". Detected tooling/frameworks: " + frameworkText + "."
                + (treeTruncated ? " GitHub marked the recursive tree as truncated; the index may be incomplete." : "");
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize repository analysis.", exception);
        }
    }
}
