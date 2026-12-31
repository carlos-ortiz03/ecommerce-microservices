package com.carlosortiz.ecommerce.order.model;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import java.util.UUID;

public record AdminOrderResponse(UUID customerId, @JsonUnwrapped OrderResponse order) {

	// Only the customer who placed the order may get its payment secret
	public static AdminOrderResponse from(Order order) {
		return new AdminOrderResponse(order.getCustomerId(), OrderResponse.from(order).withoutPaymentSecret());
	}

}
