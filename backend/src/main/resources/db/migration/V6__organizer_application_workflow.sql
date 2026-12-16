CREATE TABLE organizer_applications (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    organization_name VARCHAR(150) NOT NULL,
    organization_type VARCHAR(32) NOT NULL,
    position_title VARCHAR(120) NOT NULL,
    student_or_employee_id VARCHAR(100) NOT NULL,
    proof_document_url VARCHAR(2048),
    justification TEXT NOT NULL,
    status VARCHAR(16) NOT NULL,
    reviewed_by UUID REFERENCES users(id),
    review_notes TEXT,
    reviewed_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_organizer_applications_status_created
    ON organizer_applications(status, created_at);
