package com.carlosortiz.ecommerce.order.exception;

import java.util.UUID;

public class QuantityLimitExceededException extends RuntimeException {

	public QuantityLimitExceededException(UUID productId, int limit) {
		super("Product " + productId + " exceeds the limit of " + limit + " per order");
	}

}
