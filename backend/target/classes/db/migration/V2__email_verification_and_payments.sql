ALTER TABLE users
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE email_verification_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_email_verification_tokens_user_id ON email_verification_tokens(user_id);

CREATE TABLE payment_sessions (
    id UUID PRIMARY KEY,
    reference_id VARCHAR(36) NOT NULL UNIQUE,
    external_session_id VARCHAR(255) UNIQUE,
    external_payment_id VARCHAR(255),
    checkout_url VARCHAR(255),
    amount_in_centavos BIGINT NOT NULL,
    status VARCHAR(255) NOT NULL,
    user_id UUID NOT NULL REFERENCES users(id),
    expires_at TIMESTAMP WITH TIME ZONE,
    paid_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

ALTER TABLE ticket_orders
    ADD COLUMN payment_session_id UUID REFERENCES payment_sessions(id);

CREATE INDEX idx_ticket_orders_payment_session_id ON ticket_orders(payment_session_id);
CREATE INDEX idx_payment_sessions_user_id ON payment_sessions(user_id);

CREATE TABLE payment_webhook_events (
    id UUID PRIMARY KEY,
    event_key VARCHAR(200) NOT NULL UNIQUE,
    received_at TIMESTAMP WITH TIME ZONE NOT NULL
);
