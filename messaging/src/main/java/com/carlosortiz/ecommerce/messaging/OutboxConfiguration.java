package com.carlosortiz.ecommerce.messaging;

import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import tools.jackson.databind.json.JsonMapper;

// A service that imports this must create the outbox_events table in its own migrations
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class OutboxConfiguration {

	@Bean
	Outbox outbox(JdbcClient jdbc, JsonMapper json, Tracer tracer, Propagator propagator) {
		return new Outbox(jdbc, json, tracer, propagator);
	}

	@Bean
	OutboxRelay outboxRelay(JdbcClient jdbc, KafkaTemplate<String, Object> kafka, JsonMapper json, Tracer tracer,
			Propagator propagator) {
		return new OutboxRelay(jdbc, kafka, json, tracer, propagator);
	}

}
