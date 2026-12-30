-- Demo shirts for local use, each in S, M, L and XL. Safe to run again: shirts that already exist are left alone.
-- docker compose exec -T postgres psql -U ecommerce -d catalog < docker/demo/shirts.sql
BEGIN;

CREATE TEMPORARY TABLE demo ON COMMIT DROP AS
SELECT gen_random_uuid() AS id, shirts.*
FROM (VALUES
    ('TEE-CREW-WHITE', 'Classic Crew Tee, White', 'Midweight cotton with a ribbed crew neck.', 18.00, ARRAY[24, 36, 36, 24]),
    ('TEE-CREW-BLACK', 'Classic Crew Tee, Black', 'Midweight cotton with a ribbed crew neck.', 18.00, ARRAY[24, 36, 36, 24]),
    ('TEE-VNECK-NAVY', 'V-Neck Tee, Navy', 'Soft cotton with a shallow V-neck.', 20.00, ARRAY[16, 24, 24, 16]),
    ('TEE-POCKET-OLIVE', 'Pocket Tee, Olive', 'Relaxed fit with a chest pocket.', 22.00, ARRAY[12, 18, 18, 12]),
    ('TEE-LONG-GREY', 'Long Sleeve Tee, Grey', 'Heavier cotton with cuffed sleeves.', 28.00, ARRAY[9, 13, 13, 9]),
    ('TEE-STRIPE-BLUE', 'Striped Tee, Blue', 'Narrow blue and white stripes.', 24.00, ARRAY[0, 2, 0, 0]),
    ('POLO-PIQUE-GREEN', 'Pique Polo, Green', 'Textured cotton with a two-button collar.', 38.00, ARRAY[10, 15, 15, 10]),
    ('POLO-PIQUE-WHITE', 'Pique Polo, White', 'Textured cotton with a two-button collar.', 38.00, ARRAY[0, 0, 0, 0]),
    ('SHIRT-OXFORD-BLUE', 'Oxford Button-Down, Blue', 'Woven cotton with a button-down collar.', 55.00, ARRAY[20, 30, 30, 20]),
    ('SHIRT-LINEN-SAND', 'Linen Shirt, Sand', 'Light linen for warm days.', 64.00, ARRAY[6, 9, 9, 6]),
    ('SHIRT-FLANNEL-RED', 'Flannel Shirt, Red Check', 'Brushed cotton, warm and soft.', 58.00, ARRAY[7, 10, 10, 7]),
    ('SHIRT-DENIM-INDIGO', 'Denim Shirt, Indigo', 'Washed denim with snap buttons.', 70.00, ARRAY[5, 7, 7, 5])
) AS shirts (code, name, description, price, stock)
WHERE NOT EXISTS (SELECT 1 FROM products WHERE sku = code || '-M');

INSERT INTO styles (id, name, description, price, created_at, updated_at)
SELECT id, name, description, price, now(), now() FROM demo;

INSERT INTO products (id, style_id, sku, size, stock, version, created_at, updated_at)
SELECT gen_random_uuid(), demo.id, code || '-' || size, size, stock[position], 0, now(), now()
FROM demo CROSS JOIN unnest(ARRAY['S', 'M', 'L', 'XL']) WITH ORDINALITY AS sizes (size, position);

COMMIT;
