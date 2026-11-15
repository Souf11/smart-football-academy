CREATE TABLE academy_seasons (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    name VARCHAR(40) NOT NULL, starts_on DATE NOT NULL, ends_on DATE NOT NULL, active BOOLEAN NOT NULL,
    UNIQUE(academy_id, name), CHECK(ends_on > starts_on)
);
CREATE TABLE academy_settings (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL UNIQUE, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    name VARCHAR(120) NOT NULL, timezone VARCHAR(50) NOT NULL, language VARCHAR(5) NOT NULL,
    raw_video_retention_days INTEGER NOT NULL, current_season_id UUID REFERENCES academy_seasons(id)
);
CREATE TABLE profile_preferences (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    subject VARCHAR(255) NOT NULL, first_name VARCHAR(100) NOT NULL, last_name VARCHAR(100) NOT NULL,
    language VARCHAR(5) NOT NULL, UNIQUE(academy_id, subject)
);
