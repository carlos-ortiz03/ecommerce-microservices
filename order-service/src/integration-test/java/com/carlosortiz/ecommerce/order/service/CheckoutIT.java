package com.carlosortiz.ecommerce.order.service;

import com.carlosortiz.ecommerce.contracts.OrderCancelled;
import com.carlosortiz.ecommerce.contracts.OrderCreated;
import com.carlosortiz.ecommerce.contracts.PaymentFailed;
import com.carlosortiz.ecommerce.contracts.PaymentSucceeded;
import com.carlosortiz.ecommerce.contracts.StockRejected;
import com.carlosortiz.ecommerce.contracts.Topics;
import com.carlosortiz.ecommerce.order.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.restassured.http.ContentType;
import org.apache.kafka.clients.consumer.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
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
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CheckoutIT {

	@RegisterExtension
	static WireMockExtension catalog = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("catalog.base-url", catalog::baseUrl);
	}

	@Autowired
	private KafkaTemplate<String, Object> kafka;

	@Autowired
	private ConsumerFactory<?, ?> consumers;

	@LocalServerPort
	private int port;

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
	void failedPaymentMarksTheOrderFailed() {
		UUID order = checkout(UUID.randomUUID().toString(), productInCatalog());

		send(Topics.PAYMENTS, order, new PaymentFailed(order, "Card declined"));

		awaitStatus(order, "FAILED");
	}

	@Test
	void rejectedStockMarksTheOrderFailed() {
		UUID order = checkout(UUID.randomUUID().toString(), productInCatalog());

		send(Topics.STOCK, order, new StockRejected(order, "Not enough stock"));

		awaitStatus(order, "FAILED");
	}

	private UUID checkout(String key, UUID product) {
		return UUID.fromString(given().port(port).contentType(ContentType.JSON).header("Idempotency-Key", key)
				.body(Map.of("items", List.of(Map.of("productId", product, "quantity", 2))))
				.post("/api/orders").then().statusCode(201).extract().path("id"));
	}

	private void cancel(UUID order) {
		given().port(port).post("/api/orders/{id}/cancel", order).then().statusCode(200);
	}

	private void send(String topic, UUID order, Object event) {
		kafka.send(topic, order.toString(), event).join();
	}

	private void awaitStatus(UUID order, String expected) {
		await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(given().port(port)
				.get("/api/orders/{id}", order).<String>path("status")).isEqualTo(expected));
	}

	private List<Object> orderEventsUntilCancelled(UUID order) {
		List<Object> events = new ArrayList<>();
		try (Consumer<?, ?> consumer = consumers.createConsumer("test-" + UUID.randomUUID(), null)) {
			consumer.subscribe(List.of(Topics.ORDERS));
			await().atMost(Duration.ofSeconds(30)).until(() -> {
				consumer.poll(Duration.ofMillis(200)).forEach(received -> {
					if (order.toString().equals(received.key())) {
						events.add(received.value());
					}
				});
				return events.contains(new OrderCancelled(order));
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
