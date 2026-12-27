package com.carlosortiz.ecommerce.order.exception;

import com.carlosortiz.ecommerce.order.model.OrderStatus;

import java.util.UUID;

public class InvalidOrderTransitionException extends RuntimeException {

	public InvalidOrderTransitionException(UUID id, OrderStatus current, OrderStatus next) {
		super("Order " + id + " is " + current + " and cannot become " + next);
	}

}
