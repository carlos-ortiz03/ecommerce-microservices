CREATE INDEX orders_newest_first ON orders (created_at DESC, id DESC);
CREATE INDEX orders_status_newest_first ON orders (status, created_at DESC, id DESC);
