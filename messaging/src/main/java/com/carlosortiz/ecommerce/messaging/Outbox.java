package com.carlosortiz.ecommerce.messaging;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

public class Outbox {

	private final JdbcClient jdbc;

	private final JsonMapper json;

	public Outbox(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	// Call this in the transaction that saves the change: the change and its event are then stored together or not at all
	@Transactional(propagation = Propagation.MANDATORY)
	public void publish(String topic, UUID orderId, Object event) {
		jdbc.sql("""
				INSERT INTO outbox_events (id, topic, record_key, event_type, payload)
				VALUES (:id, :topic, :key, :type, :payload)
				""")
				.param("id", UUID.randomUUID())
				.param("topic", topic)
				.param("key", orderId.toString())
				.param("type", event.getClass().getName())
				.param("payload", json.writeValueAsString(event))
				.update();
	}

}
