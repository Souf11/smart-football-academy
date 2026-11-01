CREATE TABLE medical_records (
    id UUID PRIMARY KEY,
    player_id UUID NOT NULL,
    team_id UUID NOT NULL,
    recorded_on DATE NOT NULL,
    summary VARCHAR(1000) NOT NULL
);

CREATE INDEX medical_records_player_team_date_idx ON medical_records (player_id, team_id, recorded_on DESC);
