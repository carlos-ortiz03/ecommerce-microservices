package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.contracts.EventHeaders;
import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.PaymentRequired;
import com.carlosortiz.ecommerce.contracts.PaymentSucceeded;
import com.carlosortiz.ecommerce.contracts.StockRejected;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.order.TestTokens;
import com.carlosortiz.ecommerce.order.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Import(TestcontainersConfiguration.class)
@AutoConfigureTracing
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {"messaging.retry.initial-interval=10ms", "management.tracing.export.otlp.enabled=false"})
class CheckoutIT {

	@RegisterExtension
	static WireMockExtension catalog = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("catalog.base-url", catalog::baseUrl);
		registry.add("AUTH_SERVICE_URL", catalog::baseUrl);
	}

	@Autowired
	private KafkaTemplate<String, Object> kafka;

	@Autowired
	private ConsumerFactory<?, ?> consumers;

	@Autowired
	private KafkaContainer broker;

	@Autowired
	private JdbcClient jdbc;

	@LocalServerPort
	private int port;

	private final UUID customerId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		TestTokens.publishKeys(catalog);
	}

	@Test
	void repeatedCheckoutPublishesOrderCreatedOnlyOnce() {
		UUID product = productInCatalog();
		String key = UUID.randomUUID().toString();

		UUID order = checkout(key, product);
		checkout(key, product);
		cancel(order);

		assertThat(orderEventsUntilCancelled(order)).containsExactly(
				new OrderCreated(order, new BigDecimal("20.00"), List.of(new OrderCreated.Item(product, 2))),
				new OrderCancelled(order));
	}

	@Test
	void successfulPaymentMarksTheOrderPaid() {
		UUID order = checkout(UUID.randomUUID().toString(), productInCatalog());

		send(Topics.PAYMENTS, order, new PaymentSucceeded(order, new BigDecimal("20.00")));

		awaitStatus(order, "PAID");
	}

	@Test
	void onlyTheCustomerGetsThePaymentSecretAndOnlyUntilTheOrderIsPaid() {
		UUID order = checkout(UUID.randomUUID().toString(), productInCatalog());

		send(Topics.PAYMENTS, order, new PaymentRequired(order, "cs_test_1_secret_1"));
		await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
				assertThat(paymentSecret(order)).isEqualTo("cs_test_1_secret_1"));
		assertThat(given().port(port).auth().oauth2(TestTokens.ofAdmin()).get("/api/admin/orders?size=100")
				.then().statusCode(200).extract().asString()).contains(order.toString()).doesNotContain("cs_test_1_secret_1");

		send(Topics.PAYMENTS, order, new PaymentSucceeded(order, new BigDecimal("20.00")));
		awaitStatus(order, "PAID");
		assertThat(paymentSecret(order)).isNull();
	}

	@Test
	void failedPaymentMarksTheOrderFailed() {
		UUID order = checkout(UUID.randomUUID().toString(), productInCatalog());

		send(Topics.PAYMENTS, order, new PaymentFailed(order, "Card declined"));

		awaitStatus(order, "FAILED");
		assertThat(customer().get("/api/orders/{id}", order).<String>path("failureReason")).isEqualTo("Card declined");
	}

	@Test
	void rejectedStockMarksTheOrderFailed() {
		UUID order = checkout(UUID.randomUUID().toString(), productInCatalog());

		send(Topics.STOCK, order, new StockRejected(order, "Not enough stock"));

		awaitStatus(order, "FAILED");
		assertThat(customer().get("/api/orders/{id}", order).<String>path("failureReason")).isEqualTo("Not enough stock");
	}

	@Test
	void ordersPlacedDuringAKafkaOutageArePublishedAfterwards() {
		UUID product = productInCatalog();
		UUID order;
		broker.getDockerClient().pauseContainerCmd(broker.getContainerId()).exec();
		try {
			order = checkout(UUID.randomUUID().toString(), product);
			cancel(order);
			assertThat(jdbc.sql("SELECT count(*) FROM outbox_events WHERE record_key = :key")
					.param("key", order.toString()).query(Long.class).single()).isEqualTo(2);
		}
		finally {
			broker.getDockerClient().unpauseContainerCmd(broker.getContainerId()).exec();
		}

		assertThat(orderEventsUntilCancelled(order)).startsWith(
				new OrderCreated(order, new BigDecimal("20.00"), List.of(new OrderCreated.Item(product, 2))));
	}

	@Test
	void everyPublishedEventHasItsOwnId() {
		UUID order = checkout(UUID.randomUUID().toString(), productInCatalog());
		cancel(order);

		assertThat(recordsUntil(Topics.ORDERS, order, new OrderCancelled(order)))
				.extracting(event -> UUID.fromString(
						new String(event.headers().lastHeader(EventHeaders.EVENT_ID).value())))
				.hasSizeGreaterThanOrEqualTo(2)
				.doesNotHaveDuplicates();
	}

	@Test
	void publishedEventContinuesTheTraceOfTheRequest() {
		UUID product = productInCatalog();
		String traceId = UUID.randomUUID().toString().replace("-", "");
		UUID order = UUID.fromString(customer().contentType(ContentType.JSON)
				.header("Idempotency-Key", UUID.randomUUID().toString())
				.header("traceparent", "00-" + traceId + "-00f067aa0ba902b7-01")
				.header("correlation-id", "checkout-42")
				.body(Map.of("items", List.of(Map.of("productId", product, "quantity", 2))))
				.post("/api/orders").then().statusCode(201).extract().path("id"));

		ConsumerRecord<?, ?> published = recordsUntil(Topics.ORDERS, order,
				new OrderCreated(order, new BigDecimal("20.00"), List.of(new OrderCreated.Item(product, 2))))
				.getFirst();

		assertThat(header(published, "traceparent")).startsWith("00-" + traceId + "-").endsWith("-01");
		assertThat(header(published, "correlation-id")).isEqualTo("checkout-42");
	}

	@Test
	void eventThatKeepsFailingIsMovedToTheDeadLetterTopic() {
		UUID unknownOrder = UUID.randomUUID();
		PaymentSucceeded failing = new PaymentSucceeded(unknownOrder, new BigDecimal("20.00"));
		send(Topics.PAYMENTS, unknownOrder, failing);

		assertThat(eventsUntil(Topics.deadLetter(Topics.PAYMENTS, "order-service"), unknownOrder, failing))
				.containsExactly(failing);
	}

	private static String header(ConsumerRecord<?, ?> message, String name) {
		return new String(message.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
	}

	private RequestSpecification customer() {
		return given().port(port).auth().oauth2(TestTokens.of(customerId));
	}

	private UUID checkout(String key, UUID product) {
		return UUID.fromString(customer().contentType(ContentType.JSON).header("Idempotency-Key", key)
				.body(Map.of("items", List.of(Map.of("productId", product, "quantity", 2))))
				.post("/api/orders").then().statusCode(201).extract().path("id"));
	}

	private String paymentSecret(UUID order) {
		return customer().get("/api/orders/{id}", order).path("paymentClientSecret");
	}

	private void cancel(UUID order) {
		customer().post("/api/orders/{id}/cancel", order).then().statusCode(200);
	}

	private void send(String topic, UUID order, Object event) {
		kafka.send(topic, order.toString(), event).join();
	}

	private void awaitStatus(UUID order, String expected) {
		await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(customer()
				.get("/api/orders/{id}", order).<String>path("status")).isEqualTo(expected));
	}

	private List<Object> orderEventsUntilCancelled(UUID order) {
		return eventsUntil(Topics.ORDERS, order, new OrderCancelled(order));
	}

	private List<Object> eventsUntil(String topic, UUID order, Object last) {
		return recordsUntil(topic, order, last).stream().<Object>map(ConsumerRecord::value).toList();
	}

	private List<ConsumerRecord<?, ?>> recordsUntil(String topic, UUID order, Object last) {
		List<ConsumerRecord<?, ?>> events = new ArrayList<>();
		try (Consumer<?, ?> consumer = consumers.createConsumer("test-" + UUID.randomUUID(), null)) {
			consumer.subscribe(List.of(topic));
			await().atMost(Duration.ofSeconds(30)).until(() -> {
				consumer.poll(Duration.ofMillis(200)).forEach(received -> {
					if (order.toString().equals(received.key())) {
						events.add(received);
					}
				});
				return events.stream().anyMatch(event -> last.equals(event.value()));
			});
		}
		return events;
	}

	private static UUID productInCatalog() {
		UUID id = UUID.randomUUID();
		catalog.stubFor(get("/api/products/" + id).willReturn(okJson("""
				{"id": "%s", "sku": "MUG", "name": "Mug", "price": 10.00, "stock": 5}
				""".formatted(id))));
		return id;
	}

}
