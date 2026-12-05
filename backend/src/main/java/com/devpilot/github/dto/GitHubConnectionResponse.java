package com.devpilot.github.dto;

import java.time.Instant;
import com.devpilot.github.entity.GitHubConnection;

public record GitHubConnectionResponse(Long githubUserId, String login, String name, String scopes, Instant connectedAt) {
    public static GitHubConnectionResponse from(GitHubConnection c) {
        return new GitHubConnectionResponse(c.getGithubUserId(), c.getGithubLogin(), c.getGithubName(), c.getScopes(), c.getConnectedAt());
    }
}
