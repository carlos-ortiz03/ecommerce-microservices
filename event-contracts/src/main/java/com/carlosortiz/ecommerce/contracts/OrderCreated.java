package com.carlosortiz.ecommerce.contracts;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

// Only add optional fields to events: old events stay in Kafka and services deploy at different times
public record OrderCreated(UUID orderId, BigDecimal total, List<Item> items) implements OrderEvent {

	public record Item(UUID productId, int quantity) {
	}

}
