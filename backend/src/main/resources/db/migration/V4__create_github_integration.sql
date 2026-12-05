CREATE TABLE github_connections (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    github_user_id BIGINT NOT NULL,
    github_login VARCHAR(100) NOT NULL,
    github_name VARCHAR(200),
    encrypted_access_token TEXT NOT NULL,
    token_expires_at TIMESTAMPTZ,
    scopes VARCHAR(500) NOT NULL,
    connected_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_github_connections_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_github_connections_user UNIQUE (user_id),
    CONSTRAINT uq_github_connections_github_user UNIQUE (github_user_id)
);

CREATE TABLE github_oauth_states (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    state_hash CHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_github_oauth_states_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_github_oauth_states_hash UNIQUE (state_hash)
);

CREATE INDEX idx_github_oauth_states_expiry ON github_oauth_states (expires_at);

CREATE TABLE workspace_repositories (
    id UUID PRIMARY KEY,
    workspace_id UUID NOT NULL,
    github_repository_id BIGINT NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    html_url VARCHAR(500) NOT NULL,
    default_branch VARCHAR(200) NOT NULL,
    is_private BOOLEAN NOT NULL DEFAULT FALSE,
    connected_by UUID NOT NULL,
    connected_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_workspace_repositories_workspace FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT fk_workspace_repositories_user FOREIGN KEY (connected_by) REFERENCES users (id),
    CONSTRAINT uq_workspace_repositories_repo UNIQUE (workspace_id, github_repository_id)
);

CREATE INDEX idx_workspace_repositories_workspace ON workspace_repositories (workspace_id);
