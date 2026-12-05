package com.devpilot.task.planning;

import java.util.List;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Component;

import com.devpilot.intelligence.entity.RepositoryAnalysis;
import com.devpilot.intelligence.entity.RepositoryFile;
import com.devpilot.task.entity.CodingTask;

@Component
public class HeuristicTaskPlanningProvider implements TaskPlanningProvider {
    private final ObjectMapper objectMapper;

    public HeuristicTaskPlanningProvider(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }
    @Override
    public TaskPlan createPlan(CodingTask task, RepositoryAnalysis analysis, List<RepositoryFile> files) {
        List<String> likelyFiles = files.stream()
                .filter(file -> {
                    String path = file.getPath().toLowerCase();
                    return path.endsWith("readme.md") || path.endsWith("pom.xml")
                            || path.endsWith("package.json") || path.contains("/src/")
                            || path.contains("/test/") || path.contains("/tests/");
                })
                .limit(30).map(RepositoryFile::getPath).toList();

        List<String> assumptions = List.of(
                "The request is scoped to the selected connected repository.",
                "Repository analysis is based on the latest indexed Git tree and may need refreshing.",
                "No repository code will be executed until an isolated execution environment is available."
        );
        List<String> steps = List.of(
                "Inspect the task description and confirm acceptance criteria.",
                "Review the repository summary, project manifests, and likely relevant files.",
                "Identify the smallest set of files that need to change and outline the implementation.",
                "Prepare a patch proposal with focused tests; do not modify the default branch.",
                "Run the repository's detected validation commands in an isolated environment.",
                "Present the diff and test results for explicit human review."
        );
        List<String> validations = analysis == null ? List.of()
                : safeCommandList(analysis.getTestCommandsJson());
        return new TaskPlan(task.getTitle() + ": " + task.getDescription(), assumptions,
                steps, likelyFiles, validations,
                "Never push commits, open a pull request, or merge changes without explicit user approval.");
    }

    private List<String> safeCommandList(String json) {
        if (json == null || json.isBlank() || "[]".equals(json.trim())) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception ignored) {
            return List.of();
        }
    }
}
