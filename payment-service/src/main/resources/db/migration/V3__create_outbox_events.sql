-- Events waiting to be published. A row is written in the same transaction as the change it announces
-- and deleted once Kafka has confirmed it. "sequence" is the publishing order.
CREATE TABLE outbox_events (
    id         UUID PRIMARY KEY,
    sequence   BIGINT       GENERATED ALWAYS AS IDENTITY UNIQUE,
    topic      VARCHAR(100) NOT NULL,
    record_key VARCHAR(100) NOT NULL,
    event_type VARCHAR(255) NOT NULL,
    payload    TEXT         NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
