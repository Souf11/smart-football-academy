CREATE TABLE player_team_memberships (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL REFERENCES players(id) ON DELETE CASCADE,
    team_id UUID NOT NULL,
    CONSTRAINT uq_player_additional_team UNIQUE(academy_id, player_id, team_id)
);
CREATE INDEX idx_player_additional_team ON player_team_memberships(academy_id, team_id, player_id);
