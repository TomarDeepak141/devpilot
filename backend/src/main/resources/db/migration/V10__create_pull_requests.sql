CREATE TABLE pull_requests (
    id UUID PRIMARY KEY,
    task_id UUID NOT NULL UNIQUE,
    github_repository_id BIGINT NOT NULL,
    repository_full_name VARCHAR(200) NOT NULL,
    pull_request_number BIGINT NOT NULL,
    html_url VARCHAR(500) NOT NULL,
    branch_name VARCHAR(200) NOT NULL,
    base_branch VARCHAR(200) NOT NULL,
    head_commit_sha VARCHAR(64) NOT NULL,
    state VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pull_requests_task FOREIGN KEY (task_id) REFERENCES coding_tasks (id) ON DELETE CASCADE,
    CONSTRAINT uq_pull_requests_repository_number UNIQUE (github_repository_id, pull_request_number)
);

CREATE INDEX idx_pull_requests_repository ON pull_requests (github_repository_id, created_at DESC);
