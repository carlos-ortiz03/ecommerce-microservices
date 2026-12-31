package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.PaymentRequired;
import com.carlosortiz.ecommerce.contracts.PaymentSucceeded;
import com.carlosortiz.ecommerce.contracts.StockRejected;
import com.carlosortiz.ecommerce.contracts.Topics;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@KafkaListener(topics = {Topics.STOCK, Topics.PAYMENTS})
public class CheckoutListener {

	private final OrderService orders;

	public CheckoutListener(OrderService orders) {
		this.orders = orders;
	}

	@KafkaHandler
	void on(PaymentRequired event) {
		orders.requirePayment(event.orderId(), event.clientSecret());
	}

	@KafkaHandler
	void on(PaymentSucceeded event) {
		orders.markPaid(event.orderId());
	}

	@KafkaHandler
	void on(PaymentFailed event) {
		orders.markFailed(event.orderId(), event.reason());
	}

	@KafkaHandler
	void on(StockRejected event) {
		orders.markFailed(event.orderId(), event.reason());
	}

	@KafkaHandler(isDefault = true)
	void ignore(Object event) {
	}

}
