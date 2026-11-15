CREATE TABLE account_invitations (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    email VARCHAR(254) NOT NULL, role VARCHAR(40) NOT NULL, token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL, team_ids TEXT NOT NULL, player_ids TEXT NOT NULL,
    invited_by VARCHAR(255) NOT NULL, accepted_by VARCHAR(255), accepted_at TIMESTAMP WITH TIME ZONE, revoked BOOLEAN NOT NULL
);
CREATE INDEX ix_invitation_academy_email ON account_invitations(academy_id, email);
