CREATE TABLE payments (
    id UUID PRIMARY KEY,
    player_id UUID NOT NULL,
    team_id UUID NOT NULL,
    amount NUMERIC(10,2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL CHECK (currency = 'MAD'),
    due_date DATE NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'PAID', 'CANCELLED'))
);

CREATE INDEX payments_player_team_due_idx ON payments (player_id, team_id, due_date DESC);
