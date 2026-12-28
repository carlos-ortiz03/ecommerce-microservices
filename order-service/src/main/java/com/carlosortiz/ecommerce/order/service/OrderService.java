package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.messaging.Outbox;
import com.carlosortiz.ecommerce.order.exception.CatalogUnavailableException;
import com.carlosortiz.ecommerce.order.exception.IdempotencyKeyReusedException;
import com.carlosortiz.ecommerce.order.exception.OrderNotFoundException;
import com.carlosortiz.ecommerce.order.exception.QuantityLimitExceededException;
import com.carlosortiz.ecommerce.order.model.CreateOrderRequest;
import com.carlosortiz.ecommerce.order.model.Order;
import com.carlosortiz.ecommerce.order.model.OrderItem;
import com.carlosortiz.ecommerce.order.model.OrderResponse;
import com.carlosortiz.ecommerce.order.model.OrderStatus;
import com.carlosortiz.ecommerce.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class OrderService {

	private static final Logger log = LoggerFactory.getLogger(OrderService.class);

	private final OrderRepository repository;

	private final CatalogClient catalog;

	private final Outbox outbox;

	private final TransactionOperations transactions;

	private final Duration catalogTimeBudget;

	public OrderService(OrderRepository repository, CatalogClient catalog, Outbox outbox,
			TransactionOperations transactions, @Value("${catalog.time-budget}") Duration catalogTimeBudget) {
		this.repository = repository;
		this.catalog = catalog;
		this.outbox = outbox;
		this.transactions = transactions;
		this.catalogTimeBudget = catalogTimeBudget;
	}

	// Never call another service inside a transaction: it holds a database connection while waiting
	public OrderResponse create(String idempotencyKey, CreateOrderRequest request) {
		Map<UUID, Integer> quantities = new LinkedHashMap<>();
		request.items().forEach(item -> quantities.merge(item.productId(), item.quantity(), Integer::sum));

		quantities.forEach((productId, quantity) -> {
			if (quantity > CreateOrderRequest.MAX_QUANTITY) {
				throw new QuantityLimitExceededException(productId, CreateOrderRequest.MAX_QUANTITY);
			}
		});

		Optional<Order> earlier = repository.findByIdempotencyKey(idempotencyKey);
		if (earlier.isPresent()) {
			return replay(earlier.get(), quantities);
		}

		Order order = new Order(idempotencyKey, priceItems(quantities));
		try {
			transactions.executeWithoutResult(status -> {
				repository.saveAndFlush(order);
				outbox.publish(Topics.ORDERS, order.getId(), created(order));
			});
		}
		catch (DataIntegrityViolationException ex) {
			return replay(repository.findByIdempotencyKey(idempotencyKey).orElseThrow(() -> ex), quantities);
		}
		log.info("Order {} placed", order.getId());
		return OrderResponse.from(order);
	}

	private static OrderCreated created(Order order) {
		return new OrderCreated(order.getId(), order.getTotal(), order.getItems().stream()
				.map(item -> new OrderCreated.Item(item.productId(), item.quantity())).toList());
	}

	private static OrderResponse replay(Order earlier, Map<UUID, Integer> quantities) {
		Map<UUID, Integer> earlierQuantities = earlier.getItems().stream()
				.collect(Collectors.toMap(OrderItem::productId, OrderItem::quantity));
		if (!earlierQuantities.equals(quantities)) {
			throw new IdempotencyKeyReusedException();
		}
		return OrderResponse.from(earlier);
	}

	private List<OrderItem> priceItems(Map<UUID, Integer> quantities) {
		long start = System.nanoTime();
		List<OrderItem> items = new ArrayList<>();
		quantities.forEach((productId, quantity) -> {
			items.add(OrderItem.snapshotOf(catalog.getProduct(productId), quantity));
			if (System.nanoTime() - start > catalogTimeBudget.toNanos()) {
				throw new CatalogUnavailableException(null);
			}
		});
		return items;
	}

	@Transactional(readOnly = true)
	public OrderResponse get(UUID id) {
		return OrderResponse.from(find(id));
	}

	@Transactional
	public OrderResponse cancel(UUID id) {
		Order order = find(id);
		order.cancel();
		OrderResponse cancelled = OrderResponse.from(repository.saveAndFlush(order));
		outbox.publish(Topics.ORDERS, id, new OrderCancelled(id));
		return cancelled;
	}

	@Transactional
	public void markPaid(UUID id) {
		Order order = find(id);
		if (isStillPending(order, OrderStatus.PAID)) {
			order.markPaid();
			log.info("Order {} paid", id);
		}
	}

	@Transactional
	public void markFailed(UUID id, String reason) {
		Order order = find(id);
		if (isStillPending(order, OrderStatus.FAILED)) {
			log.info("Order {} failed: {}", id, reason);
			order.markFailed();
		}
	}

	// Events can arrive twice or after a cancellation: skip them, never throw, or they are retried for nothing
	private static boolean isStillPending(Order order, OrderStatus next) {
		if (order.getStatus() == OrderStatus.PENDING) {
			return true;
		}
		log.info("Order {} is already {}; ignoring the change to {}", order.getId(), order.getStatus(), next);
		return false;
	}

	private Order find(UUID id) {
		return repository.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
	}

}
