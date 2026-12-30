package com.carlosortiz.ecommerce.catalog.exception;

public class InvalidStockChangeException extends RuntimeException {

	public InvalidStockChangeException(int stock, int change) {
		super(change < 0 ? "Only " + stock + " in stock, so " + -(long) change + " can't be removed"
				: "That is more stock than a product can have");
	}

}
