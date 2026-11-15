CREATE TABLE category_threshold (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, category VARCHAR(30) NOT NULL,
    sprint_kmh DOUBLE PRECISION NOT NULL CHECK (sprint_kmh BETWEEN 0.1 AND 60),
    high_intensity_kmh DOUBLE PRECISION NOT NULL CHECK (high_intensity_kmh BETWEEN 0.1 AND 60),
    version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE(academy_id, category), CHECK (high_intensity_kmh <= sprint_kmh)
);
