package com.devpilot.intelligence.dto;

import java.time.Instant;
import java.util.UUID;

import com.devpilot.intelligence.entity.RepositoryAnalysis;

public record RepositoryAnalysisResponse(
        UUID id, UUID workspaceRepositoryId, String commitSha, String summary,
        String languagesJson, String frameworksJson, String buildCommandsJson,
        String testCommandsJson, int fileCount, int indexedFileCount,
        boolean truncated, Instant indexedAt
) {
    public static RepositoryAnalysisResponse from(RepositoryAnalysis a) {
        return new RepositoryAnalysisResponse(a.getId(), a.getWorkspaceRepositoryId(), a.getCommitSha(),
                a.getSummary(), a.getLanguagesJson(), a.getFrameworksJson(), a.getBuildCommandsJson(),
                a.getTestCommandsJson(), a.getFileCount(), a.getIndexedFileCount(),
                a.isTruncated(), a.getIndexedAt());
    }
}
