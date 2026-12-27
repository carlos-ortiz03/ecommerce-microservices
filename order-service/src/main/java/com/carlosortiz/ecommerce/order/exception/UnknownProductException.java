package com.carlosortiz.ecommerce.order.exception;

import java.util.UUID;

public class UnknownProductException extends RuntimeException {

	public UnknownProductException(UUID productId) {
		super("Product " + productId + " does not exist");
	}

}
