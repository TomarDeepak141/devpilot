CREATE TABLE execution_jobs (
    id UUID PRIMARY KEY,
    task_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL,
    runner_reference VARCHAR(200),
    build_command TEXT,
    test_command TEXT,
    stdout TEXT,
    stderr TEXT,
    exit_code INTEGER,
    timed_out BOOLEAN NOT NULL DEFAULT FALSE,
    duration_ms BIGINT,
    failure_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    CONSTRAINT fk_execution_jobs_task FOREIGN KEY (task_id) REFERENCES coding_tasks (id) ON DELETE CASCADE,
    CONSTRAINT ck_execution_jobs_status CHECK (status IN ('QUEUED','RUNNING','SUCCEEDED','FAILED','TIMED_OUT','CANCELLED'))
);
CREATE INDEX idx_execution_jobs_task_created ON execution_jobs (task_id, created_at DESC);
