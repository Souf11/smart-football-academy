CREATE TABLE branches (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL, created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL, name VARCHAR(120) NOT NULL,
    city VARCHAR(120) NOT NULL, address VARCHAR(500) NOT NULL
);
CREATE TABLE facilities (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL, created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL, branch_id UUID NOT NULL REFERENCES branches(id),
    name VARCHAR(120) NOT NULL, type VARCHAR(40) NOT NULL,
    capacity INTEGER NOT NULL CHECK (capacity > 0), available BOOLEAN NOT NULL,
    CONSTRAINT uq_facility_branch_name UNIQUE (academy_id, branch_id, name)
);
CREATE INDEX idx_facility_branch ON facilities(branch_id);
CREATE TABLE coaches (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL, created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL, branch_id UUID NOT NULL REFERENCES branches(id),
    subject VARCHAR(255) NOT NULL, first_name VARCHAR(100) NOT NULL, last_name VARCHAR(100) NOT NULL,
    email VARCHAR(254) NOT NULL, qualification VARCHAR(50), CONSTRAINT uq_coach_subject UNIQUE(academy_id, subject)
);
CREATE INDEX idx_coach_branch ON coaches(branch_id);
CREATE TABLE teams (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL, created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL, branch_id UUID NOT NULL REFERENCES branches(id),
    coach_id UUID REFERENCES coaches(id), name VARCHAR(120) NOT NULL, category VARCHAR(20) NOT NULL,
    season VARCHAR(20) NOT NULL, CONSTRAINT uq_team_branch_season_name UNIQUE (academy_id, branch_id, season, name)
);
CREATE INDEX idx_team_branch ON teams(branch_id);
CREATE INDEX idx_team_coach ON teams(coach_id);
