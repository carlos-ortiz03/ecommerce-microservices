package com.carlosortiz.ecommerce.order.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
		UUID id,
		OrderStatus status,
		String failureReason,
		String paymentClientSecret,
		List<Item> items,
		BigDecimal total,
		Instant createdAt,
		Instant updatedAt) {

	public record Item(UUID productId, String sku, String productName, String size, BigDecimal unitPrice, int quantity,
			BigDecimal lineTotal) {
	}

	public static OrderResponse from(Order order) {
		List<Item> items = order.getItems().stream()
				.map(item -> new Item(item.productId(), item.sku(), item.productName(), item.size(), item.unitPrice(),
						item.quantity(), item.lineTotal()))
				.toList();
		return new OrderResponse(order.getId(), order.getStatus(), order.getFailureReason(),
				order.getPaymentClientSecret(), items, order.getTotal(), order.getCreatedAt(), order.getUpdatedAt());
	}

	OrderResponse withoutPaymentSecret() {
		return new OrderResponse(id, status, failureReason, null, items, total, createdAt, updatedAt);
	}

}
