package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.messaging.Outbox;
import com.carlosortiz.ecommerce.order.exception.CatalogUnavailableException;
import com.carlosortiz.ecommerce.order.exception.IdempotencyKeyReusedException;
import com.carlosortiz.ecommerce.order.exception.OrderNotFoundException;
import com.carlosortiz.ecommerce.order.exception.QuantityLimitExceededException;
import com.carlosortiz.ecommerce.order.model.AdminOrderResponse;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

	// Always end with the ID: orders with the same time could otherwise repeat or go missing between pages
	private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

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
	public OrderResponse create(UUID customerId, String idempotencyKey, CreateOrderRequest request) {
		Map<UUID, Integer> quantities = new LinkedHashMap<>();
		request.items().forEach(item -> quantities.merge(item.productId(), item.quantity(), Integer::sum));

		quantities.forEach((productId, quantity) -> {
			if (quantity > CreateOrderRequest.MAX_QUANTITY) {
				throw new QuantityLimitExceededException(productId, CreateOrderRequest.MAX_QUANTITY);
			}
		});

		Optional<Order> earlier = repository.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey);
		if (earlier.isPresent()) {
			return replay(earlier.get(), quantities);
		}

		Order order = new Order(customerId, idempotencyKey, priceItems(quantities));
		try {
			transactions.executeWithoutResult(status -> {
				repository.saveAndFlush(order);
				outbox.publish(Topics.ORDERS, order.getId(), created(order));
			});
		}
		catch (DataIntegrityViolationException ex) {
			return replay(repository.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey)
					.orElseThrow(() -> ex), quantities);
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
	public Page<OrderResponse> list(UUID customerId, int page, int size) {
		return repository.findByCustomerId(customerId, PageRequest.of(page, size, NEWEST_FIRST))
				.map(OrderResponse::from);
	}

	// Only for admins: customers must always go through list
	@Transactional(readOnly = true)
	public Page<AdminOrderResponse> listEveryones(OrderStatus status, int page, int size) {
		PageRequest newestFirst = PageRequest.of(page, size, NEWEST_FIRST);
		Page<Order> orders = status == null ? repository.findAll(newestFirst)
				: repository.findByStatus(status, newestFirst);
		return orders.map(AdminOrderResponse::from);
	}

	@Transactional(readOnly = true)
	public OrderResponse get(UUID customerId, UUID id) {
		return OrderResponse.from(findOwned(customerId, id));
	}

	@Transactional
	public OrderResponse cancel(UUID customerId, UUID id) {
		Order order = findOwned(customerId, id);
		order.cancel();
		OrderResponse cancelled = OrderResponse.from(repository.saveAndFlush(order));
		outbox.publish(Topics.ORDERS, id, new OrderCancelled(id));
		return cancelled;
	}

	@Transactional
	public void requirePayment(UUID id, String clientSecret) {
		Order order = find(id);
		if (order.getStatus() == OrderStatus.PENDING) {
			order.requirePayment(clientSecret);
			log.info("Order {} is waiting for the customer to pay", id);
		}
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
			order.markFailed(reason);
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

	// Use this for every customer request: another customer's order must look like one that doesn't exist
	private Order findOwned(UUID customerId, UUID id) {
		return repository.findByIdAndCustomerId(id, customerId).orElseThrow(() -> new OrderNotFoundException(id));
	}

	private Order find(UUID id) {
		return repository.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
	}

}
