CREATE TABLE injuries (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL, team_id UUID NOT NULL, injured_on DATE NOT NULL, expected_return_on DATE,
    resolved_on DATE, status VARCHAR(20) NOT NULL, diagnosis TEXT NOT NULL, treatment TEXT, return_protocol TEXT,
    recorded_by VARCHAR(255) NOT NULL
);
CREATE INDEX idx_injuries_player_date ON injuries(academy_id, player_id, injured_on);
CREATE TABLE player_availability (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL, team_id UUID NOT NULL, status VARCHAR(20) NOT NULL,
    CONSTRAINT uq_availability_player UNIQUE (academy_id, player_id)
);
CREATE TABLE training_loads (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL, session_id UUID NOT NULL, trained_on DATE NOT NULL,
    duration_minutes INTEGER NOT NULL CHECK (duration_minutes BETWEEN 1 AND 1440),
    perceived_exertion INTEGER NOT NULL CHECK (perceived_exertion BETWEEN 0 AND 10),
    recorded_by VARCHAR(255) NOT NULL, CONSTRAINT uq_load_player_session UNIQUE (academy_id, player_id, session_id)
);
CREATE INDEX idx_load_player_date ON training_loads(academy_id, player_id, trained_on);
CREATE TABLE medical_access_audit (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL, record_id UUID, actor VARCHAR(255) NOT NULL, action VARCHAR(40) NOT NULL
);
CREATE INDEX idx_medical_audit_player ON medical_access_audit(academy_id, player_id, created_at);
