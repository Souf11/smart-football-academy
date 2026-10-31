CREATE TABLE team_metrics (
    id UUID PRIMARY KEY,
    team_id UUID NOT NULL,
    metric VARCHAR(100) NOT NULL,
    value NUMERIC(18, 6) NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_team_metrics_team_recorded ON team_metrics (team_id, recorded_at DESC, id DESC);
