package com.carlosortiz.ecommerce.auth.exception;

public class EmailTakenException extends RuntimeException {

	public EmailTakenException() {
		super("An account with this email already exists");
	}

}
