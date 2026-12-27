package com.carlosortiz.ecommerce.notification.service;

import com.carlosortiz.ecommerce.contracts.EventHeaders;
import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.PaymentSucceeded;
import com.carlosortiz.ecommerce.contracts.StockRejected;
import com.carlosortiz.ecommerce.contracts.StockReserved;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.notification.TestcontainersConfiguration;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Import({TestcontainersConfiguration.class, RecordingEmailSender.class})
@SpringBootTest(properties = "messaging.retry.initial-interval=10ms")
class NotificationIT {

	private static final int MAX_RETRIES = 5;

	private final UUID order = UUID.randomUUID();

	@Autowired
	private KafkaTemplate<String, Object> kafka;

	@Autowired
	private ConsumerFactory<?, ?> consumers;

	@Autowired
	private RecordingEmailSender emails;

	@Autowired
	private DefaultErrorHandler errorHandler;

	@Test
	void everyStepTheCustomerCaresAboutSendsAnEmail() {
		send(Topics.ORDERS, new OrderCreated(order, new BigDecimal("20.00"), List.of()));
		send(Topics.STOCK, new StockReserved(order, new BigDecimal("20.00")));
		send(Topics.STOCK, new StockRejected(order, "Not enough stock"));
		send(Topics.PAYMENTS, new PaymentSucceeded(order, new BigDecimal("20.00")));
		send(Topics.PAYMENTS, new PaymentFailed(order, "Card declined"));
		send(Topics.ORDERS, new OrderCancelled(order));

		await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(emails.subjectsFor(order))
				.containsExactlyInAnyOrder("Order received", "Order failed", "Payment received", "Payment failed",
						"Order cancelled"));
	}

	@Test
	void repeatedEventSendsOneEmail() {
		UUID eventId = UUID.randomUUID();
		OrderCreated created = new OrderCreated(order, new BigDecimal("20.00"), List.of());
		send(Topics.ORDERS, created, eventId);
		send(Topics.ORDERS, created, eventId);
		send(Topics.ORDERS, new OrderCancelled(order));

		awaitSubjects("Order received", "Order cancelled");
	}

	@Test
	void temporaryFailureIsRetriedBeforeLaterEvents() {
		emails.failNext(order, MAX_RETRIES, new IllegalStateException("Mail server is down"));
		send(Topics.ORDERS, new OrderCreated(order, new BigDecimal("20.00"), List.of()));
		send(Topics.ORDERS, new OrderCancelled(order));

		awaitSubjects("Order received", "Order cancelled");
	}

	@Test
	void databaseOutageIsRetriedPastTheUsualLimit() {
		emails.failNext(order, MAX_RETRIES + 2, new DataAccessResourceFailureException("Database is down"));
		send(Topics.ORDERS, new OrderCreated(order, new BigDecimal("20.00"), List.of()));

		awaitSubjects("Order received");
	}

	@Test
	void eventThatKeepsFailingIsSetAsideAndLaterEventsContinue() {
		emails.failNext(order, MAX_RETRIES + 1, new IllegalStateException("Mail server is down"));
		OrderCreated failing = new OrderCreated(order, new BigDecimal("20.00"), List.of());
		send(Topics.ORDERS, failing);
		send(Topics.ORDERS, new OrderCancelled(order));

		awaitSubjects("Order cancelled");
		assertThat(firstDeadLetter()).isEqualTo(failing);
	}

	@Test
	void eventWithoutAnIdIsSetAsideWithoutRetrying() {
		List<Integer> attempts = new CopyOnWriteArrayList<>();
		errorHandler.setRetryListeners((failed, ex, attempt) -> attempts.add(attempt));
		OrderCancelled unidentified = new OrderCancelled(order);
		kafka.send(Topics.ORDERS, order.toString(), unidentified).join();

		assertThat(firstDeadLetter()).isEqualTo(unidentified);
		assertThat(attempts).hasSizeLessThanOrEqualTo(1);
		assertThat(emails.subjectsFor(order)).isEmpty();
	}

	private void awaitSubjects(String... expected) {
		String last = expected[expected.length - 1];
		await().atMost(Duration.ofSeconds(30)).until(() -> emails.subjectsFor(order).contains(last));
		assertThat(emails.subjectsFor(order)).containsExactly(expected);
	}

	private void send(String topic, Object event) {
		send(topic, event, UUID.randomUUID());
	}

	private void send(String topic, Object event, UUID eventId) {
		ProducerRecord<String, Object> message = new ProducerRecord<>(topic, order.toString(), event);
		message.headers().add(EventHeaders.EVENT_ID, eventId.toString().getBytes(StandardCharsets.UTF_8));
		kafka.send(message).join();
	}

	private Object firstDeadLetter() {
		List<Object> found = new ArrayList<>();
		try (Consumer<?, ?> consumer = consumers.createConsumer("test-" + UUID.randomUUID(), null)) {
			consumer.subscribe(List.of(Topics.deadLetter(Topics.ORDERS, "notification-service")));
			await().atMost(Duration.ofSeconds(30)).until(() -> {
				consumer.poll(Duration.ofMillis(200)).forEach(received -> {
					if (order.toString().equals(received.key())) {
						found.add(received.value());
					}
				});
				return !found.isEmpty();
			});
		}
		return found.getFirst();
	}

}
