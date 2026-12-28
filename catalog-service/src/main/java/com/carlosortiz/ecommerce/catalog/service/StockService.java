package com.carlosortiz.ecommerce.catalog.service;

import com.carlosortiz.ecommerce.catalog.model.Product;
import com.carlosortiz.ecommerce.catalog.model.ReservationStatus;
import com.carlosortiz.ecommerce.catalog.model.StockReservation;
import com.carlosortiz.ecommerce.catalog.repository.ProductRepository;
import com.carlosortiz.ecommerce.catalog.repository.StockReservationRepository;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.StockEvent;
import com.carlosortiz.ecommerce.contracts.StockRejected;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class StockService {

	private static final Logger log = LoggerFactory.getLogger(StockService.class);

	private final ProductRepository products;

	private final StockReservationRepository reservations;

	public StockService(ProductRepository products, StockReservationRepository reservations) {
		this.products = products;
		this.reservations = reservations;
	}

	// Kafka can deliver an event twice: look up the saved decision first and answer with it, never decide again
	@Transactional
	public Optional<StockEvent> reserve(OrderCreated order) {
		StockReservation reservation = reservations.findById(order.orderId())
				.orElseGet(() -> reservations.save(decide(order)));
		log.info("Stock for order {}: {}", order.orderId(), reservation.getStatus());
		return switch (reservation.getStatus()) {
			case RESERVED -> Optional.of(new StockReserved(order.orderId(), order.total()));
			case REJECTED -> Optional.of(new StockRejected(order.orderId(), "Not enough stock"));
			case RELEASED -> Optional.empty();
		};
	}

	// Always record a release, even with nothing to release: an OrderCreated that arrives late must not take stock
	@Transactional
	public void release(UUID orderId) {
		StockReservation reservation = reservations.findById(orderId)
				.orElseGet(() -> reservations.save(StockReservation.releasedBeforeReserving(orderId)));
		if (reservation.getStatus() != ReservationStatus.RESERVED) {
			return;
		}
		Map<UUID, Integer> quantities = reservation.getQuantities();
		products.findAllForUpdate(quantities.keySet())
				.forEach(product -> product.returnStock(quantities.get(product.getId())));
		reservation.release();
	}

	private StockReservation decide(OrderCreated order) {
		Map<UUID, Integer> quantities = order.items().stream()
				.collect(Collectors.toMap(OrderCreated.Item::productId, OrderCreated.Item::quantity, Integer::sum));
		List<Product> locked = products.findAllForUpdate(quantities.keySet());

		boolean available = locked.size() == quantities.size()
				&& locked.stream().allMatch(product -> product.hasStock(quantities.get(product.getId())));
		if (!available) {
			return StockReservation.rejected(order.orderId(), quantities);
		}
		locked.forEach(product -> product.takeStock(quantities.get(product.getId())));
		return StockReservation.reserved(order.orderId(), quantities);
	}

}
