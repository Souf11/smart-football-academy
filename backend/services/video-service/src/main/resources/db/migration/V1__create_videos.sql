CREATE TABLE videos (
    id UUID PRIMARY KEY,
    team_id UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    object_key VARCHAR(1024) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_videos_team_created ON videos (team_id, created_at DESC, id DESC);
