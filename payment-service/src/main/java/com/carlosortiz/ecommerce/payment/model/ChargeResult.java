package com.carlosortiz.ecommerce.payment.model;

public record ChargeResult(boolean approved, String declineReason) {

	public static ChargeResult success() {
		return new ChargeResult(true, null);
	}

	public static ChargeResult declined(String reason) {
		return new ChargeResult(false, reason);
	}

}
