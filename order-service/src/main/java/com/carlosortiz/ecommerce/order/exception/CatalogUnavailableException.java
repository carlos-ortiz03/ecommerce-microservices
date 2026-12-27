package com.carlosortiz.ecommerce.order.exception;

public class CatalogUnavailableException extends RuntimeException {

	public CatalogUnavailableException(Throwable cause) {
		super("Could not get product details from the catalog", cause);
	}

}
