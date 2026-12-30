package com.carlosortiz.ecommerce.order.model;

import com.carlosortiz.ecommerce.order.exception.InvalidOrderTransitionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

	@Test
	void newOrderIsPendingAndTotalsItsLines() {
		Order order = new Order(UUID.randomUUID(), "key-1", List.of(item("19.99", 2), item("5.00", 3)));

		assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
		assertThat(order.getTotal()).isEqualByComparingTo("54.98");
	}

	@Test
	void orderWithoutItemsIsRejected() {
		assertThatThrownBy(() -> new Order(UUID.randomUUID(), "key-1", List.of())).isInstanceOf(IllegalArgumentException.class);
	}

	@ParameterizedTest
	@CsvSource({"PAID", "FAILED", "CANCELLED"})
	void pendingOrderCanReachEveryFinalStatus(OrderStatus target) {
		Order order = new Order(UUID.randomUUID(), "key-1", List.of(item("1.00", 1)));

		moveTo(order, target);

		assertThat(order.getStatus()).isEqualTo(target);
	}

	@ParameterizedTest
	@CsvSource({
			"PAID,PAID", "PAID,FAILED", "PAID,CANCELLED",
			"FAILED,PAID", "FAILED,FAILED", "FAILED,CANCELLED",
			"CANCELLED,PAID", "CANCELLED,FAILED", "CANCELLED,CANCELLED"})
	void finalStatusNeverChanges(OrderStatus current, OrderStatus next) {
		Order order = new Order(UUID.randomUUID(), "key-1", List.of(item("1.00", 1)));
		moveTo(order, current);

		assertThatThrownBy(() -> moveTo(order, next)).isInstanceOf(InvalidOrderTransitionException.class);
		assertThat(order.getStatus()).isEqualTo(current);
	}

	@Test
	void failedOrderKeepsItsReason() {
		Order order = new Order(UUID.randomUUID(), "key-1", List.of(item("1.00", 1)));

		order.markFailed("Card declined");

		assertThat(order.getFailureReason()).isEqualTo("Card declined");
	}

	private static void moveTo(Order order, OrderStatus status) {
		switch (status) {
			case PAID -> order.markPaid();
			case FAILED -> order.markFailed("Card declined");
			case CANCELLED -> order.cancel();
			case PENDING -> throw new IllegalArgumentException("Nothing moves back to PENDING");
		}
	}

	private static OrderItem item(String price, int quantity) {
		return new OrderItem(UUID.randomUUID(), "SKU-1", "Crew Tee", "M", new BigDecimal(price), quantity);
	}

}
