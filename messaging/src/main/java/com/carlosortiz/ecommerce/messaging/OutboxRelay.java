package com.carlosortiz.ecommerce.messaging;

import com.carlosortiz.ecommerce.contracts.EventHeaders;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.mapping.DefaultJacksonJavaTypeMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;

public class OutboxRelay {

	private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

	private final JdbcClient jdbc;

	private final KafkaTemplate<String, Object> kafka;

	public OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, Object> kafka) {
		this.jdbc = jdbc;
		this.kafka = kafka;
	}

	// Send one event at a time and stop at the first failure: an order's events must never overtake each other
	@Scheduled(fixedDelayString = "${messaging.outbox.poll-interval:500ms}")
	@Transactional
	public void publishPending() {
		for (PendingEvent event : lockPending()) {
			try {
				kafka.send(toRecord(event)).join();
			}
			catch (RuntimeException ex) {
				log.warn("Could not publish event {}; it stays in the outbox", event.id(), ex);
				return;
			}
			jdbc.sql("DELETE FROM outbox_events WHERE id = :id").param("id", event.id()).update();
		}
	}

	// Never add SKIP LOCKED: a second instance could then publish an order's later event first
	private List<PendingEvent> lockPending() {
		return jdbc.sql("""
				SELECT id, topic, record_key, event_type, payload
				FROM outbox_events ORDER BY sequence LIMIT 100 FOR UPDATE
				""").query(PendingEvent.class).list();
	}

	private static ProducerRecord<String, Object> toRecord(PendingEvent event) {
		ProducerRecord<String, Object> message =
				new ProducerRecord<>(event.topic(), event.recordKey(), event.payload().getBytes(UTF_8));
		message.headers()
				.add(EventHeaders.EVENT_ID, event.id().toString().getBytes(UTF_8))
				.add(DefaultJacksonJavaTypeMapper.DEFAULT_CLASSID_FIELD_NAME, event.eventType().getBytes(UTF_8));
		return message;
	}

	record PendingEvent(UUID id, String topic, String recordKey, String eventType, String payload) {
	}

}
