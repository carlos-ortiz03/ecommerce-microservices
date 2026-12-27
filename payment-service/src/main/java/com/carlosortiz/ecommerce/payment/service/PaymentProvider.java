package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.payment.model.ChargeResult;

import java.math.BigDecimal;
import java.util.UUID;

// Implementations must use the order ID as the provider's idempotency key: a call can be repeated after a crash
public interface PaymentProvider {

	ChargeResult charge(UUID orderId, BigDecimal amount);

	// Must do nothing when the order was never charged: a cancelled payment may have stopped before the charge
	void refund(UUID orderId, BigDecimal amount);

}
