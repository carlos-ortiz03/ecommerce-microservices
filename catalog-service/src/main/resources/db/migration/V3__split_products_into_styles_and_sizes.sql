CREATE TABLE styles (
    id          UUID PRIMARY KEY,
    name        VARCHAR(255)   NOT NULL,
    description TEXT,
    price       NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
    version     BIGINT         NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ    NOT NULL,
    updated_at  TIMESTAMPTZ    NOT NULL
);

-- Products keep their IDs, because orders, carts and stock reservations point at them
INSERT INTO styles (id, name, description, price, created_at, updated_at)
SELECT id, name, description, price, created_at, updated_at FROM products;

ALTER TABLE products ADD COLUMN style_id UUID REFERENCES styles (id);
ALTER TABLE products ADD COLUMN size VARCHAR(10)
    CHECK (size IN ('XS', 'S', 'M', 'L', 'XL', 'XXL', 'ONE_SIZE'));
UPDATE products SET style_id = id, size = 'ONE_SIZE';
ALTER TABLE products ALTER COLUMN style_id SET NOT NULL;
ALTER TABLE products ALTER COLUMN size SET NOT NULL;
ALTER TABLE products ADD CONSTRAINT products_style_size_unique UNIQUE (style_id, size);

ALTER TABLE products DROP COLUMN name;
ALTER TABLE products DROP COLUMN description;
ALTER TABLE products DROP COLUMN price;
