ALTER TABLE posttrack.tracking_events ADD COLUMN published_at TIMESTAMPTZ;
CREATE INDEX idx_pending_tracking_events ON posttrack.tracking_events (occurred_at, id)
    WHERE published_at IS NULL;
