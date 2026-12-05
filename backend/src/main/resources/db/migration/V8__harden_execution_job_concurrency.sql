ALTER TABLE execution_jobs
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX uq_execution_jobs_one_active_per_task
    ON execution_jobs (task_id)
    WHERE status IN ('QUEUED', 'RUNNING');
