package com.carlosortiz.ecommerce.catalog.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "stock_reservations")
public class StockReservation {

	@Id
	@Column(name = "order_id")
	private UUID orderId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ReservationStatus status;

	@ElementCollection
	@CollectionTable(name = "stock_reservation_items", joinColumns = @JoinColumn(name = "order_id"))
	@MapKeyColumn(name = "product_id")
	@Column(name = "quantity", nullable = false)
	private Map<UUID, Integer> quantities = new HashMap<>();

	@Version
	private Long version;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected StockReservation() {
	}

	private StockReservation(UUID orderId, ReservationStatus status, Map<UUID, Integer> quantities) {
		this.orderId = orderId;
		this.status = status;
		this.quantities.putAll(quantities);
	}

	public static StockReservation reserved(UUID orderId, Map<UUID, Integer> quantities) {
		return new StockReservation(orderId, ReservationStatus.RESERVED, quantities);
	}

	public static StockReservation rejected(UUID orderId, Map<UUID, Integer> quantities) {
		return new StockReservation(orderId, ReservationStatus.REJECTED, quantities);
	}

	public static StockReservation releasedBeforeReserving(UUID orderId) {
		return new StockReservation(orderId, ReservationStatus.RELEASED, Map.of());
	}

	public void release() {
		if (status != ReservationStatus.RESERVED) {
			throw new IllegalStateException("Reservation for order " + orderId + " is " + status);
		}
		status = ReservationStatus.RELEASED;
	}

	@PrePersist
	void onCreate() {
		createdAt = Instant.now();
		updatedAt = createdAt;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	public UUID getOrderId() {
		return orderId;
	}

	public ReservationStatus getStatus() {
		return status;
	}

	public Map<UUID, Integer> getQuantities() {
		return Map.copyOf(quantities);
	}

}
