package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.order.exception.CatalogUnavailableException;
import com.carlosortiz.ecommerce.order.exception.InvalidOrderTransitionException;
import com.carlosortiz.ecommerce.order.exception.OrderNotFoundException;
import com.carlosortiz.ecommerce.order.model.CatalogProduct;
import com.carlosortiz.ecommerce.order.model.CreateOrderRequest;
import com.carlosortiz.ecommerce.order.model.Order;
import com.carlosortiz.ecommerce.order.model.OrderItem;
import com.carlosortiz.ecommerce.order.model.OrderResponse;
import com.carlosortiz.ecommerce.order.model.OrderStatus;
import com.carlosortiz.ecommerce.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

	@Mock
	private OrderRepository repository;

	@Mock
	private CatalogClient catalog;

	private OrderService service;

	@BeforeEach
	void setUp() {
		service = new OrderService(repository, catalog, Duration.ofSeconds(5));
	}

	@Test
	void repeatedProductBecomesOneLineAndIsFetchedOnce() {
		UUID productId = UUID.randomUUID();
		when(catalog.getProduct(productId))
				.thenReturn(new CatalogProduct(productId, "MUG", "Mug", new BigDecimal("4.50")));
		when(repository.saveAndFlush(any(Order.class))).thenAnswer(call -> call.getArgument(0));

		OrderResponse order = service.create(new CreateOrderRequest(List.of(
				new CreateOrderRequest.Item(productId, 1), new CreateOrderRequest.Item(productId, 2))));

		assertThat(order.items()).singleElement()
				.satisfies(item -> assertThat(item.quantity()).isEqualTo(3));
		assertThat(order.total()).isEqualByComparingTo("13.50");
		verify(catalog, times(1)).getProduct(productId);
	}

	@Test
	void nothingIsSavedWhenTheCatalogIsUnavailable() {
		when(catalog.getProduct(any())).thenThrow(new CatalogUnavailableException(null));

		CreateOrderRequest request = new CreateOrderRequest(
				List.of(new CreateOrderRequest.Item(UUID.randomUUID(), 1)));

		assertThatThrownBy(() -> service.create(request)).isInstanceOf(CatalogUnavailableException.class);
		verifyNoInteractions(repository);
	}

	@Test
	void slowCatalogStopsTheOrderOnceTheTimeBudgetIsSpent() {
		service = new OrderService(repository, catalog, Duration.ofMillis(10));
		when(catalog.getProduct(any())).thenAnswer(call -> {
			Thread.sleep(50);
			return new CatalogProduct(call.getArgument(0), "MUG", "Mug", new BigDecimal("4.50"));
		});

		CreateOrderRequest request = new CreateOrderRequest(List.of(
				new CreateOrderRequest.Item(UUID.randomUUID(), 1), new CreateOrderRequest.Item(UUID.randomUUID(), 1)));

		assertThatThrownBy(() -> service.create(request)).isInstanceOf(CatalogUnavailableException.class);
		verify(catalog, times(1)).getProduct(any());
		verifyNoInteractions(repository);
	}

	@Test
	void cancelSavesTheCancelledOrder() {
		Order order = pendingOrder();
		when(repository.findById(order.getId())).thenReturn(Optional.of(order));
		when(repository.saveAndFlush(order)).thenReturn(order);

		assertThat(service.cancel(order.getId()).status()).isEqualTo(OrderStatus.CANCELLED);
		verify(repository).saveAndFlush(order);
	}

	@Test
	void paidOrderCannotBeCancelled() {
		Order order = pendingOrder();
		order.markPaid();
		when(repository.findById(order.getId())).thenReturn(Optional.of(order));

		assertThatThrownBy(() -> service.cancel(order.getId()))
				.isInstanceOf(InvalidOrderTransitionException.class)
				.hasMessageContaining("PAID");
		assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
		verify(repository, never()).saveAndFlush(any());
	}

	@Test
	void unknownOrderIsReported() {
		UUID id = UUID.randomUUID();
		when(repository.findById(id)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(id)).isInstanceOf(OrderNotFoundException.class);
	}

	private static Order pendingOrder() {
		return new Order(List.of(new OrderItem(UUID.randomUUID(), "MUG", "Mug", new BigDecimal("4.50"), 1)));
	}

}
