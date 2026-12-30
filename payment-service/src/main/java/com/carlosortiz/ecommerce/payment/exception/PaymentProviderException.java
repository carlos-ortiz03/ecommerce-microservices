package com.carlosortiz.ecommerce.payment.exception;

public class PaymentProviderException extends RuntimeException {

	public PaymentProviderException(Throwable cause) {
		super("The payment provider call failed", cause);
	}

}
