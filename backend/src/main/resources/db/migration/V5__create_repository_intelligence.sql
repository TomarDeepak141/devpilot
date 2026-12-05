CREATE TABLE repository_analyses (
    id UUID PRIMARY KEY,
    workspace_repository_id UUID NOT NULL,
    commit_sha VARCHAR(64) NOT NULL,
    summary TEXT NOT NULL,
    languages_json JSONB NOT NULL,
    frameworks_json JSONB NOT NULL,
    build_commands_json JSONB NOT NULL,
    test_commands_json JSONB NOT NULL,
    file_count INTEGER NOT NULL,
    indexed_file_count INTEGER NOT NULL,
    truncated BOOLEAN NOT NULL DEFAULT FALSE,
    indexed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_repository_analyses_repository FOREIGN KEY (workspace_repository_id)
        REFERENCES workspace_repositories (id) ON DELETE CASCADE,
    CONSTRAINT uq_repository_analyses_repository UNIQUE (workspace_repository_id)
);

CREATE TABLE repository_files (
    id UUID PRIMARY KEY,
    workspace_repository_id UUID NOT NULL,
    path VARCHAR(1000) NOT NULL,
    blob_sha VARCHAR(64),
    size_bytes BIGINT NOT NULL DEFAULT 0,
    extension VARCHAR(30),
    language VARCHAR(80),
    indexed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_repository_files_repository FOREIGN KEY (workspace_repository_id)
        REFERENCES workspace_repositories (id) ON DELETE CASCADE,
    CONSTRAINT uq_repository_files_path UNIQUE (workspace_repository_id, path)
);

CREATE INDEX idx_repository_files_repo_path ON repository_files (workspace_repository_id, path);
CREATE INDEX idx_repository_files_language ON repository_files (language);
