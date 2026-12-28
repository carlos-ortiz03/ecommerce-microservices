package com.carlosortiz.ecommerce.messaging;

import com.carlosortiz.ecommerce.messaging.OutboxRelay.PendingEvent;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;

import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

	@Mock(answer = Answers.RETURNS_DEEP_STUBS)
	private JdbcClient jdbc;

	@Mock
	private KafkaTemplate<String, Object> kafka;

	@Test
	void stopsAtTheFirstFailureAndKeepsTheRestInTheOutbox() {
		when(jdbc.sql(contains("SELECT")).query(PendingEvent.class).list())
				.thenReturn(List.of(event(), event(), event()));
		when(kafka.send(ArgumentMatchers.<ProducerRecord<String, Object>>any()))
				.thenReturn(CompletableFuture.completedFuture(null))
				.thenReturn(CompletableFuture.failedFuture(new KafkaException("Broker is down")));

		new OutboxRelay(jdbc, kafka, new JsonMapper(), Tracer.NOOP, Propagator.NOOP).publishPending();

		verify(kafka, times(2)).send(ArgumentMatchers.<ProducerRecord<String, Object>>any());
		verify(jdbc, times(1)).sql(contains("DELETE"));
	}

	private static PendingEvent event() {
		return new PendingEvent(UUID.randomUUID(), "orders", "key", "type", "{}", null);
	}

}
