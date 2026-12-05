package com.devpilot.task.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTaskRequest(
        @NotNull UUID repositoryId,
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 12000) String description
) {}
