package com.carlosortiz.ecommerce.catalog.service;

import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.StockEvent;
import com.carlosortiz.ecommerce.contracts.Topics;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@KafkaListener(topics = {Topics.ORDERS, Topics.PAYMENTS})
public class CheckoutListener {

	private final StockService stock;

	private final KafkaTemplate<String, Object> kafka;

	public CheckoutListener(StockService stock, KafkaTemplate<String, Object> kafka) {
		this.stock = stock;
		this.kafka = kafka;
	}

	@KafkaHandler
	void on(OrderCreated event) {
		stock.reserve(event).ifPresent(this::publish);
	}

	@KafkaHandler
	void on(OrderCancelled event) {
		stock.release(event.orderId());
	}

	@KafkaHandler
	void on(PaymentFailed event) {
		stock.release(event.orderId());
	}

	@KafkaHandler(isDefault = true)
	void ignore(Object event) {
	}

	// Listeners always wait for the send: a failed send must fail the listener, so the event is retried
	private void publish(StockEvent event) {
		kafka.send(Topics.STOCK, event.orderId().toString(), event).join();
	}

}
