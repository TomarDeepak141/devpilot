package com.devpilot.github.dto;

import java.time.Instant;
import java.util.UUID;
import com.devpilot.github.entity.WorkspaceRepository;

public record ConnectedRepositoryResponse(UUID id, Long githubRepositoryId, String fullName, String htmlUrl,
                                          String defaultBranch, boolean privateRepository, Instant connectedAt) {
    public static ConnectedRepositoryResponse from(WorkspaceRepository r) {
        return new ConnectedRepositoryResponse(r.getId(), r.getGithubRepositoryId(), r.getFullName(),
                r.getHtmlUrl(), r.getDefaultBranch(), r.isPrivateRepository(), r.getConnectedAt());
    }
}
