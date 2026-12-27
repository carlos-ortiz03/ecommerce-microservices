package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.contracts.OrderEvent;
import com.carlosortiz.ecommerce.contracts.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class OrderEventPublisher {

	private static final Logger log = LoggerFactory.getLogger(OrderEventPublisher.class);

	private final KafkaTemplate<String, Object> kafka;

	public OrderEventPublisher(KafkaTemplate<String, Object> kafka) {
		this.kafka = kafka;
	}

	// Publish only after the commit: other services must never react to an order that was rolled back
	@TransactionalEventListener(fallbackExecution = true)
	void publish(OrderEvent event) {
		try {
			kafka.send(Topics.ORDERS, event.orderId().toString(), event).whenComplete((result, ex) -> {
				if (ex != null) {
					logFailure(event, ex);
				}
			});
		}
		catch (KafkaException ex) {
			logFailure(event, ex);
		}
	}

	private static void logFailure(OrderEvent event, Throwable ex) {
		log.error("Could not publish {}", event, ex);
	}

}
