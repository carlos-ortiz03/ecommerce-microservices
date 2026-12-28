package com.carlosortiz.ecommerce.messaging;

import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class Outbox {

	private final JdbcClient jdbc;

	private final JsonMapper json;

	private final Tracer tracer;

	private final Propagator propagator;

	public Outbox(JdbcClient jdbc, JsonMapper json, Tracer tracer, Propagator propagator) {
		this.jdbc = jdbc;
		this.json = json;
		this.tracer = tracer;
		this.propagator = propagator;
	}

	// Call this in the transaction that saves the change: the change and its event are then stored together or not at all
	@Transactional(propagation = Propagation.MANDATORY)
	public void publish(String topic, UUID orderId, Object event) {
		jdbc.sql("""
				INSERT INTO outbox_events (id, topic, record_key, event_type, payload, trace_context)
				VALUES (:id, :topic, :key, :type, :payload, :traceContext)
				""")
				.param("id", UUID.randomUUID())
				.param("topic", topic)
				.param("key", orderId.toString())
				.param("type", event.getClass().getName())
				.param("payload", json.writeValueAsString(event))
				.param("traceContext", currentTraceContext())
				.update();
	}

	// Always save the trace with the event: the relay sends it from another thread, where the request's trace is gone
	private String currentTraceContext() {
		TraceContext context = tracer.currentTraceContext().context();
		if (context == null) {
			return null;
		}
		Map<String, String> headers = new HashMap<>();
		propagator.inject(context, headers, Map::put);
		return headers.isEmpty() ? null : json.writeValueAsString(headers);
	}

}
