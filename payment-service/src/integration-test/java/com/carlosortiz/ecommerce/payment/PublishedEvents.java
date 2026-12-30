package com.carlosortiz.ecommerce.payment;

import com.carlosortiz.ecommerce.contracts.Topics;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.common.TopicPartition;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.awaitility.Awaitility.await;

public class PublishedEvents {

	private final ConsumerFactory<?, ?> consumers;

	private final JdbcClient jdbc;

	public PublishedEvents(ConsumerFactory<?, ?> consumers, JdbcClient jdbc) {
		this.consumers = consumers;
		this.jdbc = jdbc;
	}

	public List<Object> publishedFor(UUID orderId) {
		await().atMost(Duration.ofSeconds(30)).until(() -> jdbc
				.sql("SELECT count(*) FROM outbox_events WHERE record_key = :key").param("key", orderId.toString())
				.query(Long.class).single() == 0);
		return read(consumers, Topics.PAYMENTS, orderId);
	}

	static List<Object> read(ConsumerFactory<?, ?> factory, String topic, UUID orderId) {
		List<Object> values = new ArrayList<>();
		try (Consumer<?, ?> consumer = factory.createConsumer("test-" + UUID.randomUUID(), null)) {
			List<TopicPartition> partitions = consumer.partitionsFor(topic).stream()
					.map(partition -> new TopicPartition(topic, partition.partition())).toList();
			consumer.assign(partitions);
			consumer.seekToBeginning(partitions);
			Map<TopicPartition, Long> ends = consumer.endOffsets(partitions);
			await().atMost(Duration.ofSeconds(30)).until(() -> {
				consumer.poll(Duration.ofMillis(200)).forEach(received -> {
					if (orderId.toString().equals(received.key())) {
						values.add(received.value());
					}
				});
				return ends.entrySet().stream().allMatch(end -> consumer.position(end.getKey()) >= end.getValue());
			});
		}
		return values;
	}

}
