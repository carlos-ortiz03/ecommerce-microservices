package com.carlosortiz.ecommerce.order.model;

import com.carlosortiz.ecommerce.order.exception.InvalidOrderTransitionException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class Order {

	@Id
	private UUID id;

	@Column(name = "customer_id", nullable = false, updatable = false)
	private UUID customerId;

	@Column(name = "idempotency_key", nullable = false, updatable = false, length = 100)
	private String idempotencyKey;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private OrderStatus status;

	@Column(name = "failure_reason")
	private String failureReason;

	@Column(name = "payment_client_secret")
	private String paymentClientSecret;

	@Column(nullable = false, precision = 16, scale = 2)
	private BigDecimal total;

	@ElementCollection
	@BatchSize(size = 100)
	@CollectionTable(name = "order_items", joinColumns = @JoinColumn(name = "order_id"))
	@OrderColumn(name = "line_number")
	private List<OrderItem> items = new ArrayList<>();

	@Version
	private Long version;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Order() {
	}

	public Order(UUID customerId, String idempotencyKey, List<OrderItem> items) {
		if (items.isEmpty()) {
			throw new IllegalArgumentException("An order needs at least one item");
		}
		this.id = UUID.randomUUID();
		this.customerId = customerId;
		this.idempotencyKey = idempotencyKey;
		this.status = OrderStatus.PENDING;
		this.items.addAll(items);
		this.total = items.stream().map(OrderItem::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	public void requirePayment(String clientSecret) {
		if (status != OrderStatus.PENDING) {
			throw new IllegalStateException("Order " + id + " is " + status);
		}
		paymentClientSecret = clientSecret;
	}

	public void markPaid() {
		changeStatus(OrderStatus.PAID);
	}

	public void markFailed(String reason) {
		changeStatus(OrderStatus.FAILED);
		failureReason = reason;
	}

	public void cancel() {
		changeStatus(OrderStatus.CANCELLED);
	}

	// Every status change goes through here; never add a status setter
	private void changeStatus(OrderStatus next) {
		if (!status.canChangeTo(next)) {
			throw new InvalidOrderTransitionException(id, status, next);
		}
		status = next;
		paymentClientSecret = null;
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

	public UUID getId() {
		return id;
	}

	public UUID getCustomerId() {
		return customerId;
	}

	public OrderStatus getStatus() {
		return status;
	}

	public String getFailureReason() {
		return failureReason;
	}

	public String getPaymentClientSecret() {
		return paymentClientSecret;
	}

	public BigDecimal getTotal() {
		return total;
	}

	public List<OrderItem> getItems() {
		return List.copyOf(items);
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}
