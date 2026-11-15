CREATE TABLE players (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    first_name VARCHAR(100) NOT NULL, last_name VARCHAR(100) NOT NULL, birth_date DATE NOT NULL,
    subject VARCHAR(255), team_id UUID, category VARCHAR(20) NOT NULL,
    jersey_number INTEGER NOT NULL CHECK (jersey_number BETWEEN 1 AND 99), position VARCHAR(20) NOT NULL,
    foot VARCHAR(10) NOT NULL, dossier_status VARCHAR(30) NOT NULL, enrollment_status VARCHAR(30) NOT NULL,
    admin_approved BOOLEAN NOT NULL, fee_paid BOOLEAN NOT NULL,
    photo_key VARCHAR(500), CONSTRAINT uq_player_subject UNIQUE (academy_id, subject),
    CONSTRAINT uq_player_team_jersey UNIQUE (academy_id, team_id, jersey_number)
);
CREATE INDEX idx_players_team ON players(academy_id, team_id);
CREATE INDEX idx_players_category ON players(academy_id, category);
CREATE TABLE guardians (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL REFERENCES players(id) ON DELETE CASCADE, subject VARCHAR(255) NOT NULL,
    name VARCHAR(200) NOT NULL, relationship VARCHAR(30) NOT NULL, email VARCHAR(254) NOT NULL,
    phone VARCHAR(30) NOT NULL, CONSTRAINT uq_guardian_player_subject UNIQUE (academy_id, player_id, subject)
);
CREATE TABLE player_consents (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL REFERENCES players(id) ON DELETE CASCADE, purpose VARCHAR(30) NOT NULL,
    granted BOOLEAN NOT NULL, recorded_by VARCHAR(255) NOT NULL, recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    policy_version VARCHAR(40) NOT NULL
);
CREATE INDEX idx_consents_player_purpose ON player_consents(academy_id, player_id, purpose, recorded_at);
CREATE TABLE player_documents (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL REFERENCES players(id) ON DELETE CASCADE, type VARCHAR(30) NOT NULL,
    file_name VARCHAR(255) NOT NULL, storage_key VARCHAR(500) NOT NULL UNIQUE, content_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT NOT NULL, expires_on DATE, scan_status VARCHAR(30) NOT NULL
);
CREATE INDEX idx_documents_player ON player_documents(academy_id, player_id);
CREATE INDEX idx_documents_expiration ON player_documents(academy_id, expires_on);
CREATE TABLE physical_measurements (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL REFERENCES players(id) ON DELETE CASCADE, measured_on DATE NOT NULL,
    height_cm NUMERIC(6,2), weight_kg NUMERIC(6,2), sprint30m_seconds NUMERIC(6,2),
    yo_yo_meters NUMERIC(8,2), vertical_jump_cm NUMERIC(6,2), recorded_by VARCHAR(255) NOT NULL
);
CREATE INDEX idx_measurements_player_date ON physical_measurements(academy_id, player_id, measured_on);
CREATE TABLE evaluation_criteria (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    name VARCHAR(120) NOT NULL, domain VARCHAR(20) NOT NULL,
    maximum_score INTEGER NOT NULL CHECK (maximum_score BETWEEN 1 AND 100), active BOOLEAN NOT NULL
);
CREATE TABLE player_evaluations (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL REFERENCES players(id) ON DELETE CASCADE,
    criterion_id UUID NOT NULL REFERENCES evaluation_criteria(id), session_id UUID, match_id UUID,
    evaluated_on DATE NOT NULL, score INTEGER NOT NULL CHECK (score BETWEEN 0 AND 100),
    comments VARCHAR(2000), recorded_by VARCHAR(255) NOT NULL, validated_by VARCHAR(255)
);
CREATE INDEX idx_evaluations_player_date ON player_evaluations(academy_id, player_id, evaluated_on);
CREATE TABLE player_payment_inbox (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    event_id UUID NOT NULL, CONSTRAINT uq_player_payment_event UNIQUE(academy_id, event_id)
);
