package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.PaymentEvent;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import com.carlosortiz.ecommerce.contracts.Topics;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

// Keep both topics in this one listener: an instance then handles an order's charge and cancellation one at a time
@Component
@KafkaListener(topics = {Topics.STOCK, Topics.ORDERS})
public class CheckoutListener {

	private final PaymentService payments;

	private final KafkaTemplate<String, Object> kafka;

	public CheckoutListener(PaymentService payments, KafkaTemplate<String, Object> kafka) {
		this.payments = payments;
		this.kafka = kafka;
	}

	@KafkaHandler
	void on(StockReserved event) {
		payments.pay(event).ifPresent(this::publish);
	}

	@KafkaHandler
	void on(OrderCancelled event) {
		payments.cancel(event.orderId());
	}

	@KafkaHandler(isDefault = true)
	void ignore(Object event) {
	}

	// Listeners always wait for the send: a failed send must fail the listener, so the event is retried
	private void publish(PaymentEvent event) {
		kafka.send(Topics.PAYMENTS, event.orderId().toString(), event).join();
	}

}
