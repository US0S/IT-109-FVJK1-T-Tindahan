CREATE TABLE password_reset_requests (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    email VARCHAR(150) NOT NULL,
    reason TEXT,
    status VARCHAR(20) NOT NULL,
    token_hash VARCHAR(64) UNIQUE,
    token_expires_at TIMESTAMP WITH TIME ZONE,
    reviewed_by UUID REFERENCES users(id),
    review_notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    reviewed_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_password_reset_requests_status_created
    ON password_reset_requests(status, created_at DESC);
CREATE INDEX idx_password_reset_requests_user_status
    ON password_reset_requests(user_id, status);
