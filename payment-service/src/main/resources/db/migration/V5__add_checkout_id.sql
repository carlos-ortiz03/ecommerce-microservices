-- The provider's ID for the page where the customer pays. Null when the provider answers immediately.
ALTER TABLE payments ADD COLUMN checkout_id VARCHAR(255) UNIQUE;

CREATE INDEX payments_pending_idx ON payments (created_at) WHERE status = 'PENDING';
