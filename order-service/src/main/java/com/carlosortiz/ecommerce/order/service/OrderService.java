package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.order.exception.CatalogUnavailableException;
import com.carlosortiz.ecommerce.order.exception.OrderNotFoundException;
import com.carlosortiz.ecommerce.order.exception.QuantityLimitExceededException;
import com.carlosortiz.ecommerce.order.model.CreateOrderRequest;
import com.carlosortiz.ecommerce.order.model.Order;
import com.carlosortiz.ecommerce.order.model.OrderItem;
import com.carlosortiz.ecommerce.order.model.OrderResponse;
import com.carlosortiz.ecommerce.order.repository.OrderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {

	private final OrderRepository repository;

	private final CatalogClient catalog;

	private final Duration catalogTimeBudget;

	public OrderService(OrderRepository repository, CatalogClient catalog,
			@Value("${catalog.time-budget}") Duration catalogTimeBudget) {
		this.repository = repository;
		this.catalog = catalog;
		this.catalogTimeBudget = catalogTimeBudget;
	}

	// Never call another service inside a transaction: it holds a database connection while waiting
	public OrderResponse create(CreateOrderRequest request) {
		Map<UUID, Integer> quantities = new LinkedHashMap<>();
		request.items().forEach(item -> quantities.merge(item.productId(), item.quantity(), Integer::sum));

		quantities.forEach((productId, quantity) -> {
			if (quantity > CreateOrderRequest.MAX_QUANTITY) {
				throw new QuantityLimitExceededException(productId, CreateOrderRequest.MAX_QUANTITY);
			}
		});
		return OrderResponse.from(repository.saveAndFlush(new Order(priceItems(quantities))));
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
		return OrderResponse.from(repository.saveAndFlush(order));
	}

	private Order find(UUID id) {
		return repository.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
	}

}
