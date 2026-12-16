ALTER TABLE users
    ADD COLUMN has_local_password BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE users
    ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;

CREATE TABLE email_change_requests (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    new_email VARCHAR(150) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_email_change_requests_user_id ON email_change_requests(user_id);
