package com.carlosortiz.ecommerce.order.resource;

import com.carlosortiz.ecommerce.order.TestTokens;
import com.carlosortiz.ecommerce.order.TestcontainersConfiguration;
import com.carlosortiz.ecommerce.order.model.Order;
import com.carlosortiz.ecommerce.order.model.OrderItem;
import com.carlosortiz.ecommerce.order.repository.OrderRepository;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.restassured.builder.RequestSpecBuilder;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminOrderResourceIT {

	@RegisterExtension
	static WireMockExtension auth = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("AUTH_SERVICE_URL", auth::baseUrl);
	}

	@Autowired
	private OrderRepository orders;

	@LocalServerPort
	private int port;

	private RequestSpecification admin;

	@BeforeEach
	void setUp() {
		TestTokens.publishKeys(auth);
		orders.deleteAll();
		admin = loggedInWith(TestTokens.ofAdmin());
	}

	@Test
	void adminSeesEveryonesOrdersNewestFirst() {
		UUID ana = UUID.randomUUID();
		UUID ben = UUID.randomUUID();
		String first = saveOrder(ana, order -> { });
		String second = saveOrder(ben, Order::markPaid);

		given(admin).get().then().statusCode(200)
				.body("content.id", contains(second, first))
				.body("content.customerId", contains(ben.toString(), ana.toString()))
				.body("content[0].status", equalTo("PAID"))
				.body("content[0].items[0].sku", equalTo("TEE-M"))
				.body("page.totalElements", equalTo(2));
		given(admin).queryParam("size", 1).queryParam("page", 1).get().then().statusCode(200)
				.body("content.id", contains(first));
	}

	@Test
	void statusFilterKeepsOnlyThatStatusAndShowsWhyOrdersFailed() {
		saveOrder(UUID.randomUUID(), order -> { });
		String failed = saveOrder(UUID.randomUUID(), order -> order.markFailed("Card declined"));

		given(admin).queryParam("status", "FAILED").get().then().statusCode(200)
				.body("content.id", contains(failed))
				.body("content[0].failureReason", equalTo("Card declined"))
				.body("page.totalElements", equalTo(1));
	}

	@Test
	void unknownStatusesAndInvalidPagesAreClientErrors() {
		given(admin).queryParam("status", "LOST").get().then().statusCode(400)
				.contentType("application/problem+json");
		given(admin).queryParam("page", -1).get().then().statusCode(400).body("errors", hasKey("page"));
		given(admin).queryParam("size", 101).get().then().statusCode(400).body("errors", hasKey("size"));
	}

	@Test
	void onlyAdminsMaySeeEveryonesOrders() {
		String customer = TestTokens.with(claims -> claims.claim("roles", List.of("CUSTOMER")));

		for (String token : List.of(customer, TestTokens.of(UUID.randomUUID()))) {
			given(loggedInWith(token)).get().then().statusCode(403)
					.contentType("application/problem+json")
					.body("detail", equalTo("Only an admin can do this"));
		}
		given().port(port).get("/api/admin/orders").then().statusCode(401)
				.contentType("application/problem+json");
	}

	@Test
	void adminsStillSeeOnlyTheirOwnOrdersInTheCustomerEndpoint() {
		String id = saveOrder(UUID.randomUUID(), order -> { });

		given().port(port).auth().oauth2(TestTokens.ofAdmin()).get("/api/orders/{id}", id).then().statusCode(404);
	}

	private RequestSpecification loggedInWith(String token) {
		return new RequestSpecBuilder().setPort(port).setBasePath("/api/admin/orders")
				.addHeader("Authorization", "Bearer " + token).build();
	}

	private String saveOrder(UUID customer, Consumer<Order> change) {
		OrderItem shirt = new OrderItem(UUID.randomUUID(), "TEE-M", "Tee", "M", new BigDecimal("20.00"), 1);
		Order order = new Order(customer, UUID.randomUUID().toString(), List.of(shirt));
		change.accept(order);
		return orders.saveAndFlush(order).getId().toString();
	}

}
