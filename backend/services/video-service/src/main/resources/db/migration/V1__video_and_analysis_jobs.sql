CREATE TABLE video_asset (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, team_id UUID NOT NULL, match_id UUID,
    title VARCHAR(200) NOT NULL, category VARCHAR(30) NOT NULL,
    object_key VARCHAR(255) NOT NULL UNIQUE, content_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0), uploaded_by VARCHAR(255) NOT NULL,
    state VARCHAR(20) NOT NULL CHECK (state IN ('UPLOADING','READY','DELETED')), expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    multipart_upload_id VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL, version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_video_team_created ON video_asset(team_id, created_at);
CREATE TABLE analysis_job (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, video_id UUID NOT NULL REFERENCES video_asset(id), team_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('QUEUED','DISPATCHED','SUCCEEDED','FAILED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL,
    dispatched_at TIMESTAMP WITH TIME ZONE, completed_at TIMESTAMP WITH TIME ZONE,
    attempts INTEGER NOT NULL DEFAULT 0, last_error VARCHAR(500), version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_analysis_job_dispatch ON analysis_job(status, next_attempt_at);
CREATE INDEX idx_analysis_job_video ON analysis_job(video_id, created_at);
