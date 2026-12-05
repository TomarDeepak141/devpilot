CREATE TABLE coding_tasks (
    id UUID PRIMARY KEY,
    workspace_id UUID NOT NULL,
    workspace_repository_id UUID NOT NULL,
    created_by UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    status VARCHAR(30) NOT NULL,
    plan_json TEXT,
    failure_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    CONSTRAINT fk_coding_tasks_workspace FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT fk_coding_tasks_repository FOREIGN KEY (workspace_repository_id) REFERENCES workspace_repositories (id) ON DELETE CASCADE,
    CONSTRAINT fk_coding_tasks_creator FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_coding_tasks_status CHECK (status IN ('PENDING','PLANNING','IN_PROGRESS','REVIEW_REQUIRED','COMPLETED','FAILED','CANCELLED'))
);

CREATE INDEX idx_coding_tasks_workspace_created ON coding_tasks (workspace_id, created_at DESC);
CREATE INDEX idx_coding_tasks_repository ON coding_tasks (workspace_repository_id);

CREATE TABLE task_events (
    id UUID PRIMARY KEY,
    task_id UUID NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    metadata_json TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_task_events_task FOREIGN KEY (task_id) REFERENCES coding_tasks (id) ON DELETE CASCADE
);

CREATE INDEX idx_task_events_task_created ON task_events (task_id, created_at ASC);
