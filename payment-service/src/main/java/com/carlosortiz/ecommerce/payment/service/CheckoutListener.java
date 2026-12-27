package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import com.carlosortiz.ecommerce.contracts.Topics;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

// Keep both topics in this one listener: an instance then handles an order's charge and cancellation one at a time
@Component
@KafkaListener(topics = {Topics.STOCK, Topics.ORDERS})
public class CheckoutListener {

	private final PaymentService payments;

	public CheckoutListener(PaymentService payments) {
		this.payments = payments;
	}

	@KafkaHandler
	void on(StockReserved event) {
		payments.pay(event);
	}

	@KafkaHandler
	void on(OrderCancelled event) {
		payments.cancel(event.orderId());
	}

	@KafkaHandler(isDefault = true)
	void ignore(Object event) {
	}

}
