-- Stripe's PaymentIntents replace its Checkout Sessions, so this is now the provider's ID for the payment itself.
ALTER TABLE payments RENAME COLUMN checkout_id TO provider_payment_id;
