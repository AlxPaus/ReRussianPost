CREATE TABLE tracking.postal_tracking_events (
    tracking_number VARCHAR(32) NOT NULL,
    operation_type INTEGER NOT NULL,
    operation_attribute INTEGER NOT NULL,
    status VARCHAR(255) NOT NULL,
    location VARCHAR(255) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tracking_number, occurred_at, operation_type, operation_attribute, status, location)
);

DO $$
BEGIN
    IF to_regclass('posttrack.postal_tracking_events') IS NOT NULL THEN
        INSERT INTO tracking.postal_tracking_events
            (tracking_number, operation_type, operation_attribute, status, location, occurred_at)
        SELECT tracking_number, operation_type, operation_attribute, status, location, occurred_at
        FROM posttrack.postal_tracking_events;
    END IF;
END $$;

CREATE TABLE tracking.shipment_events (
    id UUID PRIMARY KEY,
    shipment_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    location VARCHAR(255) NOT NULL,
    expected_delivery_date DATE,
    occurred_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX shipment_timeline ON tracking.shipment_events (shipment_id, occurred_at, id);
