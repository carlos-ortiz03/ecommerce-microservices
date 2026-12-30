package com.carlosortiz.ecommerce.order.model;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import java.util.UUID;

public record AdminOrderResponse(UUID customerId, @JsonUnwrapped OrderResponse order) {

	public static AdminOrderResponse from(Order order) {
		return new AdminOrderResponse(order.getCustomerId(), OrderResponse.from(order));
	}

}
