CREATE TABLE users (
    id UUID PRIMARY KEY,
    username VARCHAR(20) NOT NULL UNIQUE,
    email VARCHAR(150) UNIQUE,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(255) NOT NULL,
    full_name VARCHAR(255),
    mobile_number VARCHAR(255),
    region_code VARCHAR(255),
    region_name VARCHAR(255),
    province_code VARCHAR(255),
    province_name VARCHAR(255),
    city_code VARCHAR(255),
    city_name VARCHAR(255),
    barangay_code VARCHAR(255),
    barangay_name VARCHAR(255),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE,
    updated_at TIMESTAMP WITH TIME ZONE
);

CREATE TABLE sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    expires_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE
);

CREATE TABLE campus_events (
    id UUID PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    venue VARCHAR(255) NOT NULL,
    poster_url VARCHAR(255),
    start_at TIMESTAMP WITH TIME ZONE,
    end_at TIMESTAMP WITH TIME ZONE,
    status VARCHAR(255),
    organizer_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMP WITH TIME ZONE,
    updated_at TIMESTAMP WITH TIME ZONE
);

CREATE TABLE ticket_tiers (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES campus_events(id),
    name VARCHAR(255) NOT NULL,
    price_in_centavos INTEGER NOT NULL,
    capacity INTEGER NOT NULL,
    sold_count INTEGER NOT NULL
);

CREATE TABLE ticket_orders (
    id UUID PRIMARY KEY,
    attendee_id UUID NOT NULL REFERENCES users(id),
    tier_id UUID NOT NULL REFERENCES ticket_tiers(id),
    ticket_uuid UUID NOT NULL UNIQUE,
    quantity INTEGER NOT NULL,
    status VARCHAR(255),
    payment_reference VARCHAR(255),
    paid_at TIMESTAMP WITH TIME ZONE,
    used_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_campus_events_status_start_at ON campus_events(status, start_at);
CREATE INDEX idx_campus_events_organizer_id ON campus_events(organizer_id);
CREATE INDEX idx_ticket_tiers_event_id ON ticket_tiers(event_id);
CREATE INDEX idx_ticket_orders_attendee_id ON ticket_orders(attendee_id);
CREATE INDEX idx_ticket_orders_tier_id ON ticket_orders(tier_id);
