CREATE TABLE video_retention_policy (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL UNIQUE, raw_video_retention_days INTEGER NOT NULL CHECK (raw_video_retention_days BETWEEN 1 AND 3650),
    last_event_id UUID NOT NULL, last_event_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
