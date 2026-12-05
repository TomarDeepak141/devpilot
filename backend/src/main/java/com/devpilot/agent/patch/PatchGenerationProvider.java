package com.devpilot.agent.patch;

import java.util.List;
import com.devpilot.task.entity.CodingTask;

public interface PatchGenerationProvider {
    GeneratedPatch generate(CodingTask task, String repositorySummary, String planJson,
                            List<SourceFileContext> sourceFiles);
}
