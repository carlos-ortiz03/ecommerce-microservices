-- One row per order. The primary key is what stops a second charge for the same order.
-- amount is null only when the order was cancelled before it was charged.
CREATE TABLE payments (
    order_id       UUID PRIMARY KEY,
    status         VARCHAR(20) NOT NULL CHECK (status IN ('SUCCEEDED', 'FAILED', 'CANCELLED', 'REFUNDED')),
    amount         NUMERIC(16, 2) CHECK (amount >= 0),
    failure_reason VARCHAR(255),
    version        BIGINT      NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL,
    CHECK (amount IS NOT NULL OR status = 'CANCELLED')
);
