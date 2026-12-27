-- IDs of the events whose email was sent, so a repeated event does not send it again.
CREATE TABLE processed_events (
    event_id     UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);
