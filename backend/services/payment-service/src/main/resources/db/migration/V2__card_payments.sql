ALTER TABLE payments ADD COLUMN online_pending BOOLEAN NOT NULL DEFAULT FALSE;
CREATE TABLE card_attempts (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    payment_id UUID NOT NULL REFERENCES payments(id), provider_transaction_id UUID NOT NULL,
    token VARCHAR(255) NOT NULL, checkout_key VARCHAR(100) NOT NULL, status VARCHAR(20) NOT NULL,
    CONSTRAINT uq_card_provider_transaction UNIQUE(academy_id, provider_transaction_id),
    CONSTRAINT uq_card_checkout_key UNIQUE(academy_id, checkout_key)
);
CREATE INDEX idx_card_attempts_payment ON card_attempts(academy_id, payment_id, status);
CREATE TABLE payment_webhook_inbox (
    id UUID PRIMARY KEY, academy_id UUID NOT NULL, version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    provider_event_id VARCHAR(255) NOT NULL, provider_transaction_id UUID NOT NULL,
    CONSTRAINT uq_payment_provider_event UNIQUE(academy_id, provider_event_id)
);
