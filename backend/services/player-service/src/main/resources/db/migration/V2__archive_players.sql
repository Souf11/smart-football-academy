ALTER TABLE players ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX players_active_team_idx ON players(team_id) WHERE archived = FALSE;
