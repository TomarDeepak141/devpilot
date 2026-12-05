package com.devpilot.task.planning;

import java.util.List;
import com.devpilot.intelligence.entity.RepositoryAnalysis;
import com.devpilot.intelligence.entity.RepositoryFile;
import com.devpilot.task.entity.CodingTask;

/**
 * Provider boundary for task planning. A hosted LLM implementation can replace
 * the default provider without coupling task lifecycle code to a vendor SDK.
 */
public interface TaskPlanningProvider {
    TaskPlan createPlan(CodingTask task, RepositoryAnalysis analysis, List<RepositoryFile> files);
}
