package com.carlosortiz.ecommerce.order.exception;

public class IdempotencyKeyReusedException extends RuntimeException {

	public IdempotencyKeyReusedException() {
		super("This Idempotency-Key was already used for an order with different items");
	}

}
