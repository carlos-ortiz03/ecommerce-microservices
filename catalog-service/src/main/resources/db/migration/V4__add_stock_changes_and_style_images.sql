-- One row per change an admin made. The ID comes from the caller, so a repeated request is applied once.
-- product_id has no foreign key: the history stays when a product is deleted.
CREATE TABLE stock_changes (
    id         UUID PRIMARY KEY,
    product_id UUID         NOT NULL,
    change     INTEGER      NOT NULL CHECK (change <> 0),
    changed_by VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX stock_changes_product ON stock_changes (product_id, created_at);

-- A new photo gets a new ID, so its address can be cached forever
CREATE TABLE style_images (
    id           UUID PRIMARY KEY,
    style_id     UUID        NOT NULL UNIQUE REFERENCES styles (id) ON DELETE CASCADE,
    content_type VARCHAR(20) NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png')),
    content      BYTEA       NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL
);
