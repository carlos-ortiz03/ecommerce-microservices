package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.contracts.PaymentEvent;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.PaymentSucceeded;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import com.carlosortiz.ecommerce.payment.model.Payment;
import com.carlosortiz.ecommerce.payment.model.PaymentStatus;
import com.carlosortiz.ecommerce.payment.repository.PaymentRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

// Never call the provider inside a transaction: it holds a database connection while waiting
@Service
public class PaymentService {

	private final PaymentRepository payments;

	private final PaymentProvider provider;

	public PaymentService(PaymentRepository payments, PaymentProvider provider) {
		this.payments = payments;
		this.provider = provider;
	}

	// Always save the payment as PENDING before charging: a charge without a row could never be refunded
	public Optional<PaymentEvent> pay(StockReserved order) {
		Payment payment = payments.findById(order.orderId())
				.orElseGet(() -> payments.saveAndFlush(Payment.pending(order.orderId(), order.total())));
		if (payment.getStatus() == PaymentStatus.PENDING) {
			payment.complete(provider.charge(payment.getOrderId(), payment.getAmount()));
			payment = payments.saveAndFlush(payment);
		}
		return switch (payment.getStatus()) {
			case SUCCEEDED -> Optional.of(new PaymentSucceeded(payment.getOrderId(), payment.getAmount()));
			case FAILED -> Optional.of(new PaymentFailed(payment.getOrderId(), payment.getFailureReason()));
			case CANCELLED, REFUNDED -> Optional.empty();
			case PENDING -> throw new IllegalStateException("Payment for order " + order.orderId() + " was not completed");
		};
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
