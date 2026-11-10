CREATE TABLE posttrack.postal_tracking_events (
    tracking_number VARCHAR(32) NOT NULL,
    operation_type INTEGER NOT NULL,
    operation_attribute INTEGER NOT NULL,
    status VARCHAR(255) NOT NULL,
    location VARCHAR(255) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    UNIQUE (tracking_number, occurred_at, operation_type, operation_attribute, status, location)
);

CREATE INDEX idx_postal_tracking_events_timeline
    ON posttrack.postal_tracking_events(tracking_number, occurred_at);
