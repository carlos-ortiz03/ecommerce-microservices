package com.carlosortiz.ecommerce.catalog.exception;

public class StockChangeReusedException extends RuntimeException {

	public StockChangeReusedException() {
		super("This Idempotency-Key was already used for a different stock change");
	}

}
