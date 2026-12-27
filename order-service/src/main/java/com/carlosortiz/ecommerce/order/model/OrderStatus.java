package com.carlosortiz.ecommerce.order.model;

import java.util.Set;

public enum OrderStatus {

	PENDING, PAID, FAILED, CANCELLED;

	public boolean canChangeTo(OrderStatus next) {
		return allowedNext().contains(next);
	}

	private Set<OrderStatus> allowedNext() {
		return switch (this) {
			case PENDING -> Set.of(PAID, FAILED, CANCELLED);
			case PAID, FAILED, CANCELLED -> Set.of();
		};
	}

}
