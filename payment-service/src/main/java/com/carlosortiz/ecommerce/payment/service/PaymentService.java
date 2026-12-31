package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.contracts.PaymentEvent;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.PaymentRequired;
import com.carlosortiz.ecommerce.contracts.PaymentSucceeded;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.messaging.Outbox;
import com.carlosortiz.ecommerce.payment.model.ChargeResult;
import com.carlosortiz.ecommerce.payment.model.Payment;
import com.carlosortiz.ecommerce.payment.model.PaymentStatus;
import com.carlosortiz.ecommerce.payment.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

// Never call the provider inside a transaction: it holds a database connection while waiting
@Service
public class PaymentService {

	private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

	private static final Limit BATCH = Limit.of(100);

	private final PaymentRepository payments;

	private final PaymentProvider provider;

	private final Outbox outbox;

	private final TransactionOperations transactions;

	private final Duration timeToPay;

	public PaymentService(PaymentRepository payments, PaymentProvider provider, Outbox outbox,
			TransactionOperations transactions, @Value("${payment.time-to-pay}") Duration timeToPay) {
		this.payments = payments;
		this.provider = provider;
		this.outbox = outbox;
		this.transactions = transactions;
		this.timeToPay = timeToPay;
	}

	// Always save the payment as PENDING before charging: a charge without a row could never be refunded
	public void pay(StockReserved order) {
		Payment payment = payments.findById(order.orderId())
				.orElseGet(() -> payments.saveAndFlush(Payment.pending(order.orderId(), order.total())));
		if (payment.getStatus() == PaymentStatus.PENDING && payment.getProviderPaymentId() == null) {
			save(payment, provider.charge(payment));
		}
	}

	// Ask the provider for the result, never take it from the notification: those can repeat or arrive out of order
	public void settle(String providerPaymentId) {
		payments.findByProviderPaymentId(providerPaymentId).filter(payment -> payment.getStatus() == PaymentStatus.PENDING)
				.ifPresent(this::settle);
	}

	// Without this, a lost notification would keep the stock reserved, and a failed refund would keep the money
	@Scheduled(fixedDelayString = "${payment.unfinished-check-interval}")
	public void finishUnfinished() {
		payments.findByStatusOrderByCreatedAt(PaymentStatus.CANCELLING, BATCH)
				.forEach(payment -> tryTo(this::finishCancelling, payment));
		payments.findByStatusAndCreatedAtBeforeOrderByCreatedAt(PaymentStatus.PENDING, Instant.now().minus(timeToPay),
				BATCH).forEach(payment -> tryTo(this::settle, payment));
	}

	private static void tryTo(Consumer<Payment> step, Payment payment) {
		try {
			step.accept(payment);
		}
		catch (RuntimeException ex) {
			log.warn("Could not finish the payment for order {}; trying again later", payment.getOrderId(), ex);
		}
	}

	private void settle(Payment payment) {
		save(payment, provider.check(payment));
	}

	private void save(Payment payment, ChargeResult result) {
		UUID orderId = payment.getOrderId();
		PaymentEvent event = switch (result) {
			case ChargeResult.Approved() -> {
				payment.succeed();
				yield new PaymentSucceeded(orderId, payment.getAmount());
			}
			case ChargeResult.Declined(String reason) -> {
				payment.fail(reason);
				yield new PaymentFailed(orderId, reason);
			}
			case ChargeResult.WaitingForCustomer(String providerPaymentId, String clientSecret) -> {
				if (providerPaymentId.equals(payment.getProviderPaymentId())) {
					yield null;
				}
				payment.waitForCustomer(providerPaymentId);
				yield new PaymentRequired(orderId, clientSecret);
			}
		};
		if (event == null) {
			return;
		}
		transactions.executeWithoutResult(status -> {
			payments.saveAndFlush(payment);
			outbox.publish(Topics.PAYMENTS, orderId, event);
		});
		log.info("Payment for order {}: {}", orderId, event.getClass().getSimpleName());
	}

	// Always save CANCELLING before calling the provider: a refund that fails is then tried again until it works
	public void cancel(UUID orderId) {
		Payment payment = payments.findById(orderId).orElseGet(() -> Payment.cancelledBeforeCharge(orderId));
		switch (payment.getStatus()) {
			case PENDING, SUCCEEDED -> {
				payment.startCancelling();
				tryTo(this::finishCancelling, payments.saveAndFlush(payment));
			}
			case CANCELLING -> tryTo(this::finishCancelling, payment);
			case CANCELLED -> payments.saveAndFlush(payment);
			case FAILED, REFUNDED -> {
			}
		}
	}

	private void finishCancelling(Payment payment) {
		payment.finishCancelling(provider.refund(payment));
		payments.saveAndFlush(payment);
		log.info("Payment for order {}: {}", payment.getOrderId(), payment.getStatus());
	}

}
