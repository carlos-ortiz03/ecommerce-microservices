-- Demo shirts for local use. Safe to run again: shirts that already exist are left alone.
-- docker compose exec -T postgres psql -U ecommerce -d catalog < docker/demo/shirts.sql
INSERT INTO products (id, sku, name, description, price, stock, version, created_at, updated_at)
SELECT gen_random_uuid(), sku, name, description, price, stock, 0, now(), now()
FROM (VALUES
    ('TEE-CREW-WHITE', 'Classic Crew Tee, White', 'Midweight cotton with a ribbed crew neck.', 18.00, 120),
    ('TEE-CREW-BLACK', 'Classic Crew Tee, Black', 'Midweight cotton with a ribbed crew neck.', 18.00, 120),
    ('TEE-VNECK-NAVY', 'V-Neck Tee, Navy', 'Soft cotton with a shallow V-neck.', 20.00, 80),
    ('TEE-POCKET-OLIVE', 'Pocket Tee, Olive', 'Relaxed fit with a chest pocket.', 22.00, 60),
    ('TEE-LONG-GREY', 'Long Sleeve Tee, Grey', 'Heavier cotton with cuffed sleeves.', 28.00, 45),
    ('TEE-STRIPE-BLUE', 'Striped Tee, Blue', 'Narrow blue and white stripes.', 24.00, 2),
    ('POLO-PIQUE-GREEN', 'Pique Polo, Green', 'Textured cotton with a two-button collar.', 38.00, 50),
    ('POLO-PIQUE-WHITE', 'Pique Polo, White', 'Textured cotton with a two-button collar.', 38.00, 0),
    ('SHIRT-OXFORD-BLUE', 'Oxford Button-Down, Blue', 'Woven cotton with a button-down collar.', 55.00, 40),
    ('SHIRT-LINEN-SAND', 'Linen Shirt, Sand', 'Light linen for warm days.', 64.00, 30),
    ('SHIRT-FLANNEL-RED', 'Flannel Shirt, Red Check', 'Brushed cotton, warm and soft.', 58.00, 35),
    ('SHIRT-DENIM-INDIGO', 'Denim Shirt, Indigo', 'Washed denim with snap buttons.', 70.00, 25)
) AS shirts (sku, name, description, price, stock)
ON CONFLICT (sku) DO NOTHING;
