ALTER TABLE teams ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX teams_active_academy_idx ON teams(academy_id) WHERE archived = FALSE;
