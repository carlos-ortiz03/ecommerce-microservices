package com.carlosortiz.ecommerce.payment.exception;

public class InvalidWebhookException extends RuntimeException {

	public InvalidWebhookException(Throwable cause) {
		super("The webhook is not signed by Stripe", cause);
	}

}
