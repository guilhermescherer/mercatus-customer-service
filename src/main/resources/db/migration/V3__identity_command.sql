CREATE TABLE identity_command (
    id               UUID PRIMARY KEY,
    type             VARCHAR(32)  NOT NULL CHECK (type IN ('DISABLE_LOGIN', 'ENABLE_LOGIN')),
    identity_subject VARCHAR(255) NOT NULL,
    status           VARCHAR(16)  NOT NULL CHECK (status IN ('PENDING', 'SENT', 'DISCARDED')),
    attempts         INTEGER      NOT NULL DEFAULT 0,
    last_error       VARCHAR(500),
    created_at       TIMESTAMPTZ  NOT NULL,
    processed_at     TIMESTAMPTZ
);

CREATE INDEX idx_identity_command_pending ON identity_command (created_at) WHERE status = 'PENDING';
