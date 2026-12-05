package com.devpilot.task.planning;

import java.util.List;

public record TaskPlan(
        String objective,
        List<String> assumptions,
        List<String> steps,
        List<String> likelyRelevantFiles,
        List<String> validationCommands,
        String approvalBoundary
) {}
