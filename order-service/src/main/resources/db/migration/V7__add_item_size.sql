-- Orders placed before sizes existed have none
ALTER TABLE order_items ADD COLUMN size VARCHAR(10);
