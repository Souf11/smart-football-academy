CREATE TABLE payments (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    player_id UUID NOT NULL, client_reference VARCHAR(120) NOT NULL, plan_label VARCHAR(200) NOT NULL,
    amount NUMERIC(12,2) NOT NULL CHECK (amount > 0), currency VARCHAR(3) NOT NULL CHECK (currency = 'MAD'),
    due_date DATE NOT NULL, status VARCHAR(20) NOT NULL, mode VARCHAR(20), settlement_reference VARCHAR(120),
    idempotency_key VARCHAR(100), paid_at TIMESTAMP WITH TIME ZONE, received_by VARCHAR(255),
    recipient_email VARCHAR(254), recipient_subject VARCHAR(255), last_reminder_on DATE,
    CONSTRAINT uq_payment_client_reference UNIQUE(academy_id, client_reference),
    CONSTRAINT uq_payment_idempotency UNIQUE(academy_id, idempotency_key)
);
CREATE INDEX idx_payments_player ON payments(academy_id, player_id);
CREATE INDEX idx_payments_status_due ON payments(academy_id, status, due_date);
