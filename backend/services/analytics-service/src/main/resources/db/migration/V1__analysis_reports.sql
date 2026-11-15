CREATE TABLE analysis_request (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, video_id UUID NOT NULL, team_id UUID NOT NULL, match_id UUID,
    title VARCHAR(200) NOT NULL, category VARCHAR(30) NOT NULL, requested_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL, version BIGINT NOT NULL DEFAULT 0
);
CREATE TABLE analysis_run (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, event_id UUID NOT NULL UNIQUE, job_id UUID NOT NULL UNIQUE REFERENCES analysis_request(id),
    video_id UUID NOT NULL, team_id UUID NOT NULL, match_id UUID,
    title VARCHAR(200) NOT NULL, category VARCHAR(30) NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE NOT NULL, model_version VARCHAR(200) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL, version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_analysis_run_team_time ON analysis_run(team_id, completed_at);
CREATE TABLE player_report (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, run_id UUID NOT NULL REFERENCES analysis_run(id), player_id UUID NOT NULL,
    tracking_id VARCHAR(100) NOT NULL, identification_validated_at TIMESTAMP WITH TIME ZONE,
    identification_validated_by VARCHAR(255),
    jersey_number INTEGER NOT NULL CHECK (jersey_number BETWEEN 1 AND 99), player_name VARCHAR(200) NOT NULL,
    distance_km DOUBLE PRECISION NOT NULL CHECK (distance_km >= 0), sprints INTEGER NOT NULL CHECK (sprints >= 0),
    top_speed_kmh DOUBLE PRECISION NOT NULL CHECK (top_speed_kmh >= 0), passes INTEGER NOT NULL CHECK (passes >= 0),
    shots INTEGER NOT NULL CHECK (shots >= 0), team_possession_pct DOUBLE PRECISION NOT NULL CHECK (team_possession_pct BETWEEN 0 AND 100),
    confidence DOUBLE PRECISION NOT NULL CHECK (confidence BETWEEN 0 AND 1),
    heat_zones_json VARCHAR(100000) NOT NULL, ai_summary VARCHAR(10000) NOT NULL,
    reviewed_at TIMESTAMP WITH TIME ZONE, reviewed_by VARCHAR(255), version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (run_id, player_id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_player_report_player_review ON player_report(player_id, reviewed_at);
