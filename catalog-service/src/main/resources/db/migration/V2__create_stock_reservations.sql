-- One row per order, kept after a rejection or release so a repeated event gets the same answer.
CREATE TABLE stock_reservations (
    order_id   UUID PRIMARY KEY,
    status     VARCHAR(20) NOT NULL CHECK (status IN ('RESERVED', 'REJECTED', 'RELEASED')),
    version    BIGINT      NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

-- product_id has no foreign key: a product can be deleted while old reservations still mention it.
CREATE TABLE stock_reservation_items (
    order_id   UUID    NOT NULL REFERENCES stock_reservations (order_id),
    product_id UUID    NOT NULL,
    quantity   INTEGER NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (order_id, product_id)
);
