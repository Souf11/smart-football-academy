CREATE TABLE inbox_notifications (
    id UUID PRIMARY KEY,
    recipient_subject VARCHAR(200) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(2000) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_inbox_recipient_created ON inbox_notifications (recipient_subject, created_at DESC, id DESC);
