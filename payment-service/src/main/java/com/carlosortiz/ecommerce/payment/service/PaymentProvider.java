package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.payment.model.ChargeResult;
import com.carlosortiz.ecommerce.payment.model.Payment;

// Implementations must use the order ID as the provider's idempotency key: a call can be repeated after a crash
public interface PaymentProvider {

	ChargeResult charge(Payment payment);

	// Must also settle a payment without a provider ID: its charge may have been interrupted
	// When the time to pay is over, it must also make sure that the customer can no longer pay
	ChargeResult check(Payment payment);

	// Afterwards the customer must not have paid and must not be able to pay. Returns whether money went back.
	// Must do nothing when the order was never charged: a cancelled payment may have stopped before the charge
	boolean refund(Payment payment);

}
