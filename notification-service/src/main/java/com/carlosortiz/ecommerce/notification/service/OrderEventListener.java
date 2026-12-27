package com.carlosortiz.ecommerce.notification.service;

import com.carlosortiz.ecommerce.contracts.EventHeaders;
import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.PaymentSucceeded;
import com.carlosortiz.ecommerce.contracts.StockRejected;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.notification.model.Email;
import org.springframework.kafka.annotation.KafkaHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@KafkaListener(topics = {Topics.ORDERS, Topics.STOCK, Topics.PAYMENTS})
public class OrderEventListener {

	private final NotificationService notifications;

	public OrderEventListener(NotificationService notifications) {
		this.notifications = notifications;
	}

	@KafkaHandler
	void on(@Payload OrderCreated event, @Header(EventHeaders.EVENT_ID) String eventId) {
		send(eventId, event.orderId(), "Order received", "We received your order for " + event.total() + ".");
	}

	@KafkaHandler
	void on(@Payload OrderCancelled event, @Header(EventHeaders.EVENT_ID) String eventId) {
		send(eventId, event.orderId(), "Order cancelled", "Your order was cancelled. Any payment will be refunded.");
	}

	@KafkaHandler
	void on(@Payload StockRejected event, @Header(EventHeaders.EVENT_ID) String eventId) {
		send(eventId, event.orderId(), "Order failed", "We could not complete your order: " + event.reason() + ".");
	}

	@KafkaHandler
	void on(@Payload PaymentSucceeded event, @Header(EventHeaders.EVENT_ID) String eventId) {
		send(eventId, event.orderId(), "Payment received", "We received your payment of " + event.amount() + ".");
	}

	@KafkaHandler
	void on(@Payload PaymentFailed event, @Header(EventHeaders.EVENT_ID) String eventId) {
		send(eventId, event.orderId(), "Payment failed", "We could not take your payment: " + event.reason() + ".");
	}

	@KafkaHandler(isDefault = true)
	void ignore(Object event) {
	}

	private void send(String eventId, UUID orderId, String subject, String body) {
		notifications.notifyOnce(UUID.fromString(eventId), new Email(orderId, subject, body));
	}

}
