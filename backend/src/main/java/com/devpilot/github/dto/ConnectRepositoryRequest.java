package com.devpilot.github.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ConnectRepositoryRequest(
        @NotNull Long githubRepositoryId,
        @NotBlank @Size(max = 200) String fullName,
        @NotBlank @Size(max = 500) String htmlUrl,
        @NotBlank @Size(max = 200) String defaultBranch,
        boolean privateRepository
) {}
