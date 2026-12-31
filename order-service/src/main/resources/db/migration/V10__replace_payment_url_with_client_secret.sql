-- Stripe's page is replaced by a card form in the shop, which needs the checkout's client secret instead of a link.
-- Old links aren't kept: an order that is still unpaid fails when its hour is over.
ALTER TABLE orders DROP COLUMN payment_url;
ALTER TABLE orders ADD COLUMN payment_client_secret TEXT;
