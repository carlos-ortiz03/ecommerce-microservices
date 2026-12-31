package com.carlosortiz.ecommerce.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
public class Payment {

	@Id
	@Column(name = "order_id")
	private UUID orderId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PaymentStatus status;

	@Column(precision = 16, scale = 2)
	private BigDecimal amount;

	@Column(name = "failure_reason")
	private String failureReason;

	@Column(name = "provider_payment_id")
	private String providerPaymentId;

	@Version
	private Long version;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Payment() {
	}

	private Payment(UUID orderId, PaymentStatus status, BigDecimal amount, String failureReason) {
		this.orderId = orderId;
		this.status = status;
		this.amount = amount;
		this.failureReason = failureReason;
	}

	public static Payment pending(UUID orderId, BigDecimal amount) {
		return new Payment(orderId, PaymentStatus.PENDING, amount, null);
	}

	public static Payment cancelledBeforeCharge(UUID orderId) {
		return new Payment(orderId, PaymentStatus.CANCELLED, null, null);
	}

	public void waitForCustomer(String providerPaymentId) {
		changeStatus(PaymentStatus.PENDING, PaymentStatus.PENDING);
		this.providerPaymentId = providerPaymentId;
	}

	public void succeed() {
		changeStatus(PaymentStatus.PENDING, PaymentStatus.SUCCEEDED);
	}

	public void fail(String reason) {
		changeStatus(PaymentStatus.PENDING, PaymentStatus.FAILED);
		failureReason = reason;
	}

	public void startCancelling() {
		changeStatus(status == PaymentStatus.SUCCEEDED ? PaymentStatus.SUCCEEDED : PaymentStatus.PENDING,
				PaymentStatus.CANCELLING);
	}

	public void finishCancelling(boolean refunded) {
		changeStatus(PaymentStatus.CANCELLING, refunded ? PaymentStatus.REFUNDED : PaymentStatus.CANCELLED);
	}

	private void changeStatus(PaymentStatus expected, PaymentStatus next) {
		if (status != expected) {
			throw new IllegalStateException("Payment for order " + orderId + " is " + status);
		}
		status = next;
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

	public PaymentStatus getStatus() {
		return status;
	}

	public BigDecimal getAmount() {
		return amount;
	}

	public String getFailureReason() {
		return failureReason;
	}

	public String getProviderPaymentId() {
		return providerPaymentId;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
