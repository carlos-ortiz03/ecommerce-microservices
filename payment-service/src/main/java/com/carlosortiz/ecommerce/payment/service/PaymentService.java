package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.contracts.PaymentEvent;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.PaymentSucceeded;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.messaging.Outbox;
import com.carlosortiz.ecommerce.payment.model.Payment;
import com.carlosortiz.ecommerce.payment.model.PaymentStatus;
import com.carlosortiz.ecommerce.payment.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.util.UUID;

// Never call the provider inside a transaction: it holds a database connection while waiting
@Service
public class PaymentService {

	private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

	private final PaymentRepository payments;

	private final PaymentProvider provider;

	private final Outbox outbox;

	private final TransactionOperations transactions;

	public PaymentService(PaymentRepository payments, PaymentProvider provider, Outbox outbox,
			TransactionOperations transactions) {
		this.payments = payments;
		this.provider = provider;
		this.outbox = outbox;
		this.transactions = transactions;
	}

	// Always save the payment as PENDING before charging: a charge without a row could never be refunded
	public void pay(StockReserved order) {
		Payment payment = payments.findById(order.orderId())
				.orElseGet(() -> payments.saveAndFlush(Payment.pending(order.orderId(), order.total())));
		if (payment.getStatus() != PaymentStatus.PENDING) {
			return;
		}
		payment.complete(provider.charge(payment.getOrderId(), payment.getAmount()));
		transactions.executeWithoutResult(status -> {
			payments.saveAndFlush(payment);
			outbox.publish(Topics.PAYMENTS, payment.getOrderId(), resultOf(payment));
		});
		log.info("Payment for order {}: {}", payment.getOrderId(), payment.getStatus());
	}

	private static PaymentEvent resultOf(Payment payment) {
		return payment.getStatus() == PaymentStatus.SUCCEEDED
				? new PaymentSucceeded(payment.getOrderId(), payment.getAmount())
				: new PaymentFailed(payment.getOrderId(), payment.getFailureReason());
	}

	public void cancel(UUID orderId) {
		Payment payment = payments.findById(orderId).orElseGet(() -> Payment.cancelledBeforeCharge(orderId));
		switch (payment.getStatus()) {
			case PENDING -> {
				provider.refund(orderId, payment.getAmount());
				payment.cancelPending();
			}
			case SUCCEEDED -> {
				provider.refund(orderId, payment.getAmount());
				payment.markRefunded();
			}
			case FAILED, CANCELLED, REFUNDED -> {
			}
		}
		payments.saveAndFlush(payment);
	}

}
