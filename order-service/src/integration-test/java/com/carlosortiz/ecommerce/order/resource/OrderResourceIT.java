package com.carlosortiz.ecommerce.order.resource;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.carlosortiz.ecommerce.order.TestTokens;
import com.carlosortiz.ecommerce.order.TestcontainersConfiguration;
import com.carlosortiz.ecommerce.order.repository.OrderRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OrderResourceIT {

	@RegisterExtension
	static WireMockExtension catalog = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("catalog.base-url", catalog::baseUrl);
		registry.add("AUTH_SERVICE_URL", catalog::baseUrl);
		registry.add("spring.http.clients.read-timeout", () -> "500ms");
	}

	@Autowired
	private OrderRepository orders;

	@Autowired
	private CircuitBreakerRegistry breakers;

	@LocalServerPort
	private int port;

	private RequestSpecification api;

	private RequestSpecification otherCustomer;

	@BeforeEach
	void setUp() {
		breakers.circuitBreaker("catalog").reset();
		TestTokens.publishKeys(catalog);
		api = loggedInAs(UUID.randomUUID());
		otherCustomer = loggedInAs(UUID.randomUUID());
	}

	private RequestSpecification loggedInAs(UUID customer) {
		return new RequestSpecBuilder().setPort(port).setBasePath("/api/orders")
				.setContentType(ContentType.JSON)
				.addHeader("Authorization", "Bearer " + TestTokens.of(customer))
				.addFilter((request, response, context) -> {
					if (!request.getHeaders().hasHeaderWithName("Idempotency-Key")) {
						request.header("Idempotency-Key", UUID.randomUUID().toString());
					}
					return context.next(request, response);
				})
				.build();
	}

	@Test
	void createThenGetReturnsTheSameOrder() {
		UUID mug = productInCatalog("MUG", "19.99");
		UUID pen = productInCatalog("PEN", "5.00");

		ValidatableResponse created = given(api)
				.body(Map.of("items", List.of(line(mug, 2), line(pen, 1))))
				.post().then()
				.statusCode(201)
				.body("status", equalTo("PENDING"))
				.body("total", equalTo(44.98f));
		String id = created.extract().path("id");
		created.header("Location", "/api/orders/" + id);

		given(api).get("/{id}", id).then()
				.statusCode(200)
				.body("items", hasSize(2))
				.body("items[0].sku", equalTo("MUG"))
				.body("items[0].size", equalTo("M"))
				.body("items[0].unitPrice", equalTo(19.99f))
				.body("items[0].lineTotal", equalTo(39.98f))
				.body("items[1].sku", equalTo("PEN"))
				.body("total", equalTo(44.98f));
	}

	@Test
	void orderKeepsItsPriceWhenTheCatalogPriceChanges() {
		UUID mug = productInCatalog("MUG", "10.00");
		String id = createOrder(mug);

		stubProduct(mug, "MUG", "99.00");

		given(api).get("/{id}", id).then()
				.statusCode(200)
				.body("items[0].unitPrice", equalTo(10.00f))
				.body("total", equalTo(10.00f));
	}

	@Test
	void unknownProductIsRejected() {
		UUID missing = UUID.randomUUID();

		given(api).body(Map.of("items", List.of(line(missing, 1)))).post().then()
				.statusCode(422)
				.contentType("application/problem+json")
				.body("detail", containsString(missing.toString()));
	}

	@Test
	void slowCatalogTimesOutWith503() {
		UUID slow = UUID.randomUUID();
		catalog.stubFor(get("/api/products/" + slow)
				.willReturn(okJson(productJson(slow, "SLOW", "1.00")).withFixedDelay(3000)));

		given(api).body(Map.of("items", List.of(line(slow, 1)))).post().then()
				.statusCode(503)
				.contentType("application/problem+json");
	}

	@Test
	void failingCatalogGives503() {
		UUID broken = UUID.randomUUID();
		catalog.stubFor(get("/api/products/" + broken).willReturn(aResponse().withStatus(500)));

		given(api).body(Map.of("items", List.of(line(broken, 1)))).post().then().statusCode(503);
	}

	@Test
	void repeatedCatalogFailuresStopFurtherCalls() {
		UUID broken = UUID.randomUUID();
		catalog.stubFor(get("/api/products/" + broken).willReturn(aResponse().withStatus(500)));

		for (int i = 0; i < 8; i++) {
			given(api).body(Map.of("items", List.of(line(broken, 1)))).post().then()
					.statusCode(503)
					.contentType("application/problem+json");
		}

		catalog.verify(5, getRequestedFor(urlEqualTo("/api/products/" + broken)));
	}

	@Test
	void unknownProductsDoNotCountAsCatalogFailures() {
		for (int i = 0; i < 8; i++) {
			given(api).body(Map.of("items", List.of(line(UUID.randomUUID(), 1)))).post().then().statusCode(422);
		}

		createOrder(productInCatalog("MUG", "10.00"));
	}

	@Test
	void cancelWorksOnceThenConflicts() {
		String id = createOrder(productInCatalog("MUG", "10.00"));

		given(api).post("/{id}/cancel", id).then().statusCode(200).body("status", equalTo("CANCELLED"));
		given(api).get("/{id}", id).then().statusCode(200).body("status", equalTo("CANCELLED"));

		given(api).post("/{id}/cancel", id).then()
				.statusCode(409)
				.contentType("application/problem+json");
	}

	@Test
	void invalidRequestsListTheRejectedFields() {
		given(api).body(Map.of("items", List.of())).post().then()
				.statusCode(400).body("errors", hasKey("items"));

		given(api).body(Map.of("items", List.of(line(UUID.randomUUID(), 0)))).post().then()
				.statusCode(400).body("errors", hasKey("items[0].quantity"));

		given(api).body("{\"items\": [null]}").post().then().statusCode(400);
		given(api).body("not json").post().then().statusCode(400);
	}

	@Test
	void repeatedLinesCannotExceedTheQuantityLimit() {
		UUID mug = productInCatalog("MUG", "1.00");

		given(api).body(Map.of("items", List.of(line(mug, 100), line(mug, 1)))).post().then()
				.statusCode(400)
				.contentType("application/problem+json")
				.body("detail", containsString(mug.toString()));
	}

	@Test
	void fractionalQuantityIsRejected() {
		UUID mug = productInCatalog("MUG", "1.00");

		given(api).body(Map.of("items", List.of(Map.of("productId", mug, "quantity", 2.9)))).post().then()
				.statusCode(400);
	}

	@Test
	void unsupportedAcceptHeaderIsRejectedBeforeAnOrderIsCreated() {
		UUID mug = productInCatalog("MUG", "1.00");
		long before = orders.count();

		given(api).accept("application/xml").body(Map.of("items", List.of(line(mug, 1)))).post().then()
				.statusCode(406);

		assertThat(orders.count()).isEqualTo(before);
	}

	@Test
	void missingOrBadlyFormedIdsAreClientErrors() {
		given(api).get("/{id}", UUID.randomUUID()).then()
				.statusCode(404).contentType("application/problem+json");
		given(api).get("/not-a-uuid").then().statusCode(400);
	}

	@Test
	void repeatedIdempotencyKeyReturnsTheSameOrder() {
		UUID mug = productInCatalog("MUG", "10.00");
		String key = UUID.randomUUID().toString();
		long before = orders.count();

		String first = checkout(key, line(mug, 1)).statusCode(201).extract().path("id");
		checkout(key, line(mug, 1)).statusCode(201).body("id", equalTo(first)).body("items", hasSize(1));

		assertThat(orders.count()).isEqualTo(before + 1);
	}

	@Test
	void idempotencyKeyCannotBeReusedForDifferentItems() {
		UUID mug = productInCatalog("MUG", "10.00");
		String key = UUID.randomUUID().toString();
		checkout(key, line(mug, 1)).statusCode(201);

		checkout(key, line(mug, 2)).statusCode(422).contentType("application/problem+json");
	}

	@Test
	void missingOrInvalidIdempotencyKeyIsAClientError() {
		Map<String, Object> body = Map.of("items", List.of(line(UUID.randomUUID(), 1)));

		given().port(port).auth().oauth2(TestTokens.of(UUID.randomUUID()))
				.contentType(ContentType.JSON).body(body).post("/api/orders").then()
				.statusCode(400)
				.contentType("application/problem+json")
				.body("detail", containsString("Idempotency-Key"));
		checkout(" ", line(UUID.randomUUID(), 1)).statusCode(400).body("errors", hasKey("Idempotency-Key"));
		checkout("k".repeat(101), line(UUID.randomUUID(), 1)).statusCode(400)
				.body("errors", hasKey("Idempotency-Key"));
	}

	@Test
	void anotherCustomersOrderLooksLikeItDoesNotExist() {
		String id = createOrder(productInCatalog("MUG", "10.00"));
		String detail = "Order " + id + " not found";

		given(otherCustomer).get("/{id}", id).then().statusCode(404)
				.contentType("application/problem+json").body("detail", equalTo(detail));
		given(otherCustomer).post("/{id}/cancel", id).then().statusCode(404)
				.contentType("application/problem+json").body("detail", equalTo(detail));

		given(api).get("/{id}", id).then().statusCode(200).body("status", equalTo("PENDING"));
	}

	@Test
	void sameIdempotencyKeyFromAnotherCustomerCreatesTheirOwnOrder() {
		UUID mug = productInCatalog("MUG", "10.00");
		String key = UUID.randomUUID().toString();
		String first = checkout(key, line(mug, 1)).statusCode(201).extract().path("id");

		String second = given(otherCustomer).header("Idempotency-Key", key)
				.body(Map.of("items", List.of(line(mug, 1)))).post().then()
				.statusCode(201).extract().path("id");

		assertThat(second).isNotEqualTo(first);
		given(otherCustomer).get("/{id}", second).then().statusCode(200);
		given(api).get("/{id}", second).then().statusCode(404);
	}

	@Test
	void listShowsOnlyTheCustomersOwnOrdersNewestFirst() {
		UUID mug = productInCatalog("MUG", "10.00");
		String oldest = createOrder(mug);
		String middle = createOrder(mug);
		String newest = createOrder(mug);
		given(otherCustomer).body(Map.of("items", List.of(line(mug, 1)))).post().then().statusCode(201);

		given(api).get().then().statusCode(200)
				.body("content.id", contains(newest, middle, oldest))
				.body("content[0].items[0].sku", equalTo("MUG"))
				.body("page.totalElements", equalTo(3));
		given(api).queryParam("size", 2).queryParam("page", 1).get().then().statusCode(200)
				.body("content.id", contains(oldest))
				.body("page.totalPages", equalTo(2));
		given(loggedInAs(UUID.randomUUID())).get().then().statusCode(200).body("content", hasSize(0));
	}

	@Test
	void invalidPagesAreClientErrors() {
		given(api).queryParam("page", -1).get().then().statusCode(400).body("errors", hasKey("page"));
		given(api).queryParam("page", Integer.MAX_VALUE).get().then().statusCode(400).body("errors", hasKey("page"));
		given(api).queryParam("size", 0).get().then().statusCode(400).body("errors", hasKey("size"));
		given(api).queryParam("size", 101).get().then().statusCode(400).body("errors", hasKey("size"));
		given(api).queryParam("size", "many").get().then().statusCode(400);
	}

	@Test
	void everyOrderRequestNeedsAValidToken() {
		given().port(port).get("/api/orders").then().statusCode(401)
				.header("WWW-Authenticate", containsString("Bearer"))
				.contentType("application/problem+json");

		List<String> rejected = List.of("not-a-token", TestTokens.signedByAnotherKey(),
				TestTokens.with(claims -> claims.expirationTime(Date.from(Instant.now().minusSeconds(300)))),
				TestTokens.with(claims -> claims.issuer("http://somewhere-else")),
				TestTokens.with(claims -> claims.audience("web-app")),
				TestTokens.with(claims -> claims.subject("not-a-user-id")),
				TestTokens.with(claims -> claims.subject(null)));
		for (String token : rejected) {
			given().port(port).auth().oauth2(token).get("/api/orders").then()
					.statusCode(401).contentType("application/problem+json");
		}
	}

	@Test
	void healthNeedsNoToken() {
		given().port(port).get("/actuator/health").then().statusCode(200);
	}

	private ValidatableResponse checkout(String key, Map<String, Object> line) {
		return given(api).header("Idempotency-Key", key).body(Map.of("items", List.of(line))).post().then();
	}

	private String createOrder(UUID productId) {
		return given(api).body(Map.of("items", List.of(line(productId, 1)))).post().then()
				.statusCode(201).extract().path("id");
	}

	private static UUID productInCatalog(String sku, String price) {
		UUID id = UUID.randomUUID();
		stubProduct(id, sku, price);
		return id;
	}

	private static void stubProduct(UUID id, String sku, String price) {
		catalog.stubFor(get("/api/products/" + id).willReturn(okJson(productJson(id, sku, price))));
	}

	private static String productJson(UUID id, String sku, String price) {
		return """
				{"id": "%s", "sku": "%s", "name": "Product %s", "size": "M", "description": null, "price": %s, "stock": 5,
				 "version": 0, "createdAt": "2026-01-01T00:00:00Z", "updatedAt": "2026-01-01T00:00:00Z"}
				""".formatted(id, sku, sku, price);
	}

	private static Map<String, Object> line(UUID productId, int quantity) {
		return Map.of("productId", productId, "quantity", quantity);
	}

}
