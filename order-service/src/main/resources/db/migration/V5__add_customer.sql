ALTER TABLE orders ADD COLUMN customer_id UUID;
-- Orders placed before logins existed belong to nobody: no user has this ID
UPDATE orders SET customer_id = '00000000-0000-0000-0000-000000000000';
ALTER TABLE orders ALTER COLUMN customer_id SET NOT NULL;

-- Keys are chosen by clients, so two customers may pick the same one
ALTER TABLE orders DROP CONSTRAINT orders_idempotency_key_unique;
ALTER TABLE orders ADD CONSTRAINT orders_customer_idempotency_key_unique UNIQUE (customer_id, idempotency_key);

CREATE INDEX orders_customer_newest_first ON orders (customer_id, created_at DESC, id DESC);
