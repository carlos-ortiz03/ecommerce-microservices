package com.carlosortiz.ecommerce.catalog.service;

import com.carlosortiz.ecommerce.contracts.EventHeaders;
import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.StockEvent;
import com.carlosortiz.ecommerce.contracts.Topics;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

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
		ProducerRecord<String, Object> message = new ProducerRecord<>(Topics.STOCK, event.orderId().toString(), event);
		message.headers().add(EventHeaders.EVENT_ID, eventId(event).toString().getBytes(StandardCharsets.UTF_8));
		kafka.send(message).join();
	}

	// Derive the ID from the content, never randomly: a repeated OrderCreated publishes its answer again
	private static UUID eventId(StockEvent event) {
		String source = event.getClass().getSimpleName() + ":" + event.orderId();
		return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8));
	}

}
