CREATE TABLE tenant_registry (academy_id UUID PRIMARY KEY);
CREATE TABLE domain_outbox (
    id UUID PRIMARY KEY,
    academy_id UUID NOT NULL,
    version BIGINT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    event_type VARCHAR(120) NOT NULL,
    payload TEXT NOT NULL,
    attempts INTEGER NOT NULL,
    available_at TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE
);
CREATE INDEX ix_domain_outbox_pending ON domain_outbox (academy_id, published_at, available_at);
