package com.carlosortiz.ecommerce.payment.model;

public sealed interface ChargeResult {

	record Approved() implements ChargeResult {
	}

	record Declined(String reason) implements ChargeResult {
	}

	record WaitingForCustomer(String providerPaymentId, String clientSecret) implements ChargeResult {
	}

}
