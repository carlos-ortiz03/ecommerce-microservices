package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.messaging.Outbox;
import com.carlosortiz.ecommerce.order.exception.CatalogUnavailableException;
import com.carlosortiz.ecommerce.order.exception.IdempotencyKeyReusedException;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionOperations;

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

	private static final UUID CUSTOMER = UUID.randomUUID();

	@Mock
	private OrderRepository repository;

	@Mock
	private CatalogClient catalog;

	@Mock
	private Outbox outbox;

	private OrderService service;

	@BeforeEach
	void setUp() {
		service = new OrderService(repository, catalog, outbox, TransactionOperations.withoutTransaction(),
				Duration.ofSeconds(5));
	}

	@Test
	void repeatedProductBecomesOneLineAndIsFetchedOnce() {
		UUID productId = UUID.randomUUID();
		when(catalog.getProduct(productId))
				.thenReturn(new CatalogProduct(productId, "TEE-M", "Crew Tee", "M", new BigDecimal("4.50")));
		when(repository.saveAndFlush(any(Order.class))).thenAnswer(call -> call.getArgument(0));

		OrderResponse order = service.create(CUSTOMER, "key-1", new CreateOrderRequest(List.of(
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

		assertThatThrownBy(() -> service.create(CUSTOMER, "key-1", request)).isInstanceOf(CatalogUnavailableException.class);
		verify(repository, never()).saveAndFlush(any());
		verifyNoInteractions(outbox);
	}

	@Test
	void slowCatalogStopsTheOrderOnceTheTimeBudgetIsSpent() {
		service = new OrderService(repository, catalog, outbox, TransactionOperations.withoutTransaction(),
				Duration.ofMillis(10));
		when(catalog.getProduct(any())).thenAnswer(call -> {
			Thread.sleep(50);
			return new CatalogProduct(call.getArgument(0), "TEE-M", "Crew Tee", "M", new BigDecimal("4.50"));
		});

		CreateOrderRequest request = new CreateOrderRequest(List.of(
				new CreateOrderRequest.Item(UUID.randomUUID(), 1), new CreateOrderRequest.Item(UUID.randomUUID(), 1)));

		assertThatThrownBy(() -> service.create(CUSTOMER, "key-1", request)).isInstanceOf(CatalogUnavailableException.class);
		verify(catalog, times(1)).getProduct(any());
		verify(repository, never()).saveAndFlush(any());
		verifyNoInteractions(outbox);
	}

	@Test
	void cancelSavesTheCancelledOrder() {
		Order order = pendingOrder();
		when(repository.findByIdAndCustomerId(order.getId(), CUSTOMER)).thenReturn(Optional.of(order));
		when(repository.saveAndFlush(order)).thenReturn(order);

		assertThat(service.cancel(CUSTOMER, order.getId()).status()).isEqualTo(OrderStatus.CANCELLED);
		verify(repository).saveAndFlush(order);
		verify(outbox).publish(Topics.ORDERS, order.getId(), new OrderCancelled(order.getId()));
	}

	@Test
	void paidOrderCannotBeCancelled() {
		Order order = pendingOrder();
		order.markPaid();
		when(repository.findByIdAndCustomerId(order.getId(), CUSTOMER)).thenReturn(Optional.of(order));

		assertThatThrownBy(() -> service.cancel(CUSTOMER, order.getId()))
				.isInstanceOf(InvalidOrderTransitionException.class)
				.hasMessageContaining("PAID");
		assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
		verify(repository, never()).saveAndFlush(any());
		verifyNoInteractions(outbox);
	}

	@Test
	void unknownOrderIsReported() {
		UUID id = UUID.randomUUID();
		when(repository.findByIdAndCustomerId(id, CUSTOMER)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(CUSTOMER, id)).isInstanceOf(OrderNotFoundException.class);
	}

	@Test
	void newOrderIsAnnouncedWithItsItemsAndTotal() {
		UUID productId = UUID.randomUUID();
		when(catalog.getProduct(productId))
				.thenReturn(new CatalogProduct(productId, "TEE-M", "Crew Tee", "M", new BigDecimal("4.50")));

		OrderResponse order = service.create(CUSTOMER, "key-1", requestFor(productId, 2));

		verify(outbox).publish(Topics.ORDERS, order.id(), new OrderCreated(order.id(), new BigDecimal("9.00"),
				List.of(new OrderCreated.Item(productId, 2))));
	}

	@Test
	void repeatedKeyReturnsTheFirstOrderWithoutASecondCheckout() {
		Order first = pendingOrder();
		when(repository.findByCustomerIdAndIdempotencyKey(CUSTOMER, "key-1")).thenReturn(Optional.of(first));

		OrderResponse repeated = service.create(CUSTOMER, "key-1", requestFor(first.getItems().getFirst().productId(), 1));

		assertThat(repeated.id()).isEqualTo(first.getId());
		verify(repository, never()).saveAndFlush(any());
		verifyNoInteractions(catalog, outbox);
	}

	@Test
	void simultaneousRequestThatLosesTheRaceReturnsTheWinnersOrder() {
		Order winner = pendingOrder();
		UUID productId = winner.getItems().getFirst().productId();
		when(repository.findByCustomerIdAndIdempotencyKey(CUSTOMER, "key-1")).thenReturn(Optional.empty(), Optional.of(winner));
		when(catalog.getProduct(productId))
				.thenReturn(new CatalogProduct(productId, "TEE-M", "Crew Tee", "M", new BigDecimal("4.50")));
		when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate key"));

		assertThat(service.create(CUSTOMER, "key-1", requestFor(productId, 1)).id()).isEqualTo(winner.getId());
		verifyNoInteractions(outbox);
	}

	@Test
	void repeatedKeyWithDifferentItemsIsRejected() {
		Order first = pendingOrder();
		when(repository.findByCustomerIdAndIdempotencyKey(CUSTOMER, "key-1")).thenReturn(Optional.of(first));

		CreateOrderRequest different = requestFor(first.getItems().getFirst().productId(), 2);

		assertThatThrownBy(() -> service.create(CUSTOMER, "key-1", different))
				.isInstanceOf(IdempotencyKeyReusedException.class);
	}

	@Test
	void latePaymentResultDoesNotReviveACancelledOrder() {
		Order order = pendingOrder();
		order.cancel();
		when(repository.findById(order.getId())).thenReturn(Optional.of(order));

		service.markPaid(order.getId());
		service.markFailed(order.getId(), "Card declined");

		assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
	}

	private static CreateOrderRequest requestFor(UUID productId, int quantity) {
		return new CreateOrderRequest(List.of(new CreateOrderRequest.Item(productId, quantity)));
	}

	private static Order pendingOrder() {
		return new Order(CUSTOMER, "key-1", List.of(new OrderItem(UUID.randomUUID(), "TEE-M", "Crew Tee", "M", new BigDecimal("4.50"), 1)));
	}

}
