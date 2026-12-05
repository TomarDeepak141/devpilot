package com.devpilot.github.dto;

import jakarta.validation.constraints.NotNull;

public record ConnectRepositoryRequest(
        @NotNull Long githubRepositoryId
) {}
