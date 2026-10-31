CREATE TABLE players (
    id UUID PRIMARY KEY,
    team_id UUID NOT NULL,
    first_name VARCHAR(80) NOT NULL CHECK (length(trim(first_name)) > 0),
    last_name VARCHAR(80) NOT NULL CHECK (length(trim(last_name)) > 0),
    date_of_birth DATE NOT NULL,
    position VARCHAR(20) NOT NULL CHECK (position IN ('GOALKEEPER','DEFENDER','MIDFIELDER','FORWARD')),
    dominant_foot VARCHAR(5) NOT NULL CHECK (dominant_foot IN ('LEFT','RIGHT','BOTH'))
);
CREATE INDEX players_team_id_idx ON players(team_id);
