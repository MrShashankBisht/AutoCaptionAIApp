CREATE TABLE user_text_styles (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    font_id VARCHAR(64) NOT NULL,
    font_size_sp REAL NOT NULL,
    letter_spacing_em REAL NOT NULL DEFAULT 0.0,
    line_height_multiplier REAL NOT NULL DEFAULT 1.2,
    alignment VARCHAR(16) NOT NULL DEFAULT 'CENTER',
    text_color_argb BIGINT NOT NULL,
    border_color_argb BIGINT,
    has_shadow BOOLEAN NOT NULL DEFAULT FALSE,
    opacity REAL NOT NULL DEFAULT 1.0,
    scale REAL NOT NULL DEFAULT 1.0,
    default_track_lane INTEGER NOT NULL DEFAULT 0,
    animation_preset VARCHAR(32),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT chk_user_text_style_alignment CHECK (alignment IN ('START', 'CENTER', 'END')),
    CONSTRAINT chk_user_text_style_lane CHECK (default_track_lane >= 0)
);

CREATE INDEX idx_user_text_styles_user_active ON user_text_styles (user_id, deleted_at, updated_at DESC);

CREATE TABLE transcription_jobs (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    project_id UUID REFERENCES projects(id) ON DELETE SET NULL,
    whisper_job_id UUID,
    whisper_media_file_id UUID,
    whisper_result_id UUID,
    status VARCHAR(32) NOT NULL,
    language_mode VARCHAR(32) NOT NULL DEFAULT 'auto',
    detected_language VARCHAR(32),
    caption_mode VARCHAR(32) NOT NULL DEFAULT 'MULTI_LAYER',
    style_preset VARCHAR(64),
    text_style_id UUID REFERENCES user_text_styles(id) ON DELETE SET NULL,
    engine_timeline_json JSONB,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_transcription_status CHECK (status IN ('PENDING', 'UPLOADING', 'QUEUED', 'PROCESSING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_transcription_caption_mode CHECK (caption_mode IN ('SENTENCE_ONLY', 'WORD_ONLY', 'MULTI_LAYER'))
);

CREATE INDEX idx_transcription_jobs_user_created ON transcription_jobs (user_id, created_at DESC);
CREATE INDEX idx_transcription_jobs_project ON transcription_jobs (project_id);
