package com.devpilot.github.dto;

public record GitHubRepositoryResponse(Long id, String fullName, String htmlUrl, String defaultBranch,
                                       boolean privateRepository, String description, boolean archived,
                                       boolean fork, String visibility) {}
