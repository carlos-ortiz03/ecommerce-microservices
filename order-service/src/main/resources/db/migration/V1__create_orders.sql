-- "order" is a reserved word in SQL, hence the plural
CREATE TABLE orders (
    id         UUID PRIMARY KEY,
    status     VARCHAR(20)    NOT NULL CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'CANCELLED')),
    total      NUMERIC(16, 2) NOT NULL CHECK (total >= 0),
    version    BIGINT         NOT NULL,
    created_at TIMESTAMPTZ    NOT NULL,
    updated_at TIMESTAMPTZ    NOT NULL
);

-- sku, product_name and unit_price are copies taken when the order was placed.
-- product_id has no foreign key: products live in another service's database.
CREATE TABLE order_items (
    order_id     UUID           NOT NULL REFERENCES orders (id),
    line_number  INTEGER        NOT NULL,
    product_id   UUID           NOT NULL,
    sku          VARCHAR(64)    NOT NULL,
    product_name VARCHAR(255)   NOT NULL,
    unit_price   NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
    quantity     INTEGER        NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (order_id, line_number)
);
