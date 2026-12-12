CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL UNIQUE,
    display_name VARCHAR(120) NOT NULL,
    avatar_url TEXT,
    bio TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE user_auth_providers (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider VARCHAR(32) NOT NULL,
    provider_user_id VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_user_auth_provider UNIQUE (provider, provider_user_id),
    CONSTRAINT chk_auth_provider CHECK (provider IN ('GOOGLE', 'LINKEDIN'))
);

CREATE INDEX idx_user_auth_providers_user_id ON user_auth_providers (user_id);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);

CREATE TABLE projects (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(255) NOT NULL,
    project_json JSONB NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    client_updated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX idx_projects_user_active_updated ON projects (user_id, deleted_at, updated_at DESC);

CREATE TABLE project_assets (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    asset_type VARCHAR(16) NOT NULL,
    local_storage_path TEXT NOT NULL,
    storage_provider VARCHAR(32) NOT NULL DEFAULT 'LOCAL',
    s3_bucket VARCHAR(255),
    s3_object_key VARCHAR(512),
    s3_region VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_asset_type CHECK (asset_type IN ('VIDEO', 'AUDIO', 'IMAGE'))
);

CREATE INDEX idx_project_assets_project_id ON project_assets (project_id);
