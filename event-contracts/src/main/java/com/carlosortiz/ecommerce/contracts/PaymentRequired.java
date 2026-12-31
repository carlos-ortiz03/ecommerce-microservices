package com.carlosortiz.ecommerce.contracts;

import java.util.UUID;

// Never log the client secret or show it to anyone but the customer: it opens the payment form of this order
public record PaymentRequired(UUID orderId, String clientSecret) implements PaymentEvent {

	@Override
	public String toString() {
		return "PaymentRequired[orderId=" + orderId + "]";
	}

}
