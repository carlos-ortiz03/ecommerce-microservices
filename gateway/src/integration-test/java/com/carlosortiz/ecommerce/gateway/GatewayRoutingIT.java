package com.carlosortiz.ecommerce.gateway;

import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.notContaining;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@AutoConfigureTracing
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "management.tracing.export.otlp.enabled=false")
class GatewayRoutingIT {

	// Fake services speak HTTP/1.1 only, like the real ones; WireMock's HTTP/2 upgrade breaks POST bodies
	@RegisterExtension
	static WireMockExtension catalog = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().http2PlainDisabled(true)).build();

	@RegisterExtension
	static WireMockExtension orders = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().http2PlainDisabled(true)).build();

	@RegisterExtension
	static WireMockExtension auth = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().http2PlainDisabled(true)).build();

	@RegisterExtension
	static WireMockExtension payments = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().http2PlainDisabled(true)).build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("CATALOG_SERVICE_URL", catalog::baseUrl);
		registry.add("ORDER_SERVICE_URL", orders::baseUrl);
		registry.add("PAYMENT_SERVICE_URL", payments::baseUrl);
		registry.add("AUTH_SERVICE_URL", auth::baseUrl);
		registry.add("spring.http.clients.read-timeout", () -> "500ms");
	}

	@LocalServerPort
	private int port;

	private RestClient client;

	@BeforeEach
	void setUp() {
		TestTokens.publishKeys(auth);
		client = RestClient.builder().baseUrl("http://localhost:" + port)
				.defaultStatusHandler(status -> true, (request, response) -> {
				}).build();
	}

	@Test
	void productRequestsGoToTheCatalogWithTheirQuery() {
		catalog.stubFor(get("/api/products?size=5").willReturn(ok("list")));
		catalog.stubFor(get("/api/products/1").willReturn(ok("one")));

		catalog.stubFor(get("/api/styles/1").willReturn(ok("style")));

		assertThat(fetch("/api/styles/1").getBody()).isEqualTo("style");
		assertThat(fetch("/api/products?size=5").getBody()).isEqualTo("list");
		assertThat(fetch("/api/products/1").getBody()).isEqualTo("one");
	}

	@Test
	void orderRequestsGoToTheOrderServiceWithTheirBody() {
		orders.stubFor(post("/api/orders").withRequestBody(equalToJson("{\"a\":1}"))
				.willReturn(aResponse().withStatus(201).withHeader("Location", "/api/orders/7")));

		ResponseEntity<String> response = client.post().uri("/api/orders").header("Authorization", "Bearer " + TestTokens.valid("ana"))
				.contentType(MediaType.APPLICATION_JSON).body("{\"a\":1}").retrieve().toEntity(String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getHeaders().getFirst("Location")).isEqualTo("/api/orders/7");
		orders.verify(postRequestedFor(urlEqualTo("/api/orders")).withHeader("Authorization", matching("Bearer .+")));
	}

	@Test
	void adminOrderRequestsGoToTheOrderServiceWithTheirQuery() {
		orders.stubFor(get("/api/admin/orders?status=FAILED").willReturn(ok("failed orders")));

		String body = client.get().uri("/api/admin/orders?status=FAILED")
				.header("Authorization", "Bearer " + TestTokens.valid("ana")).retrieve().body(String.class);

		assertThat(body).isEqualTo("failed orders");
	}

	@Test
	void webhooksReachThePaymentServiceWithTheirExactBodyAndSignature() {
		String body = "{ \"id\":  \"evt_1\" }";
		payments.stubFor(post("/api/payments/webhook").willReturn(ok()));

		client.post().uri("/api/payments/webhook").header("Stripe-Signature", "t=1,v1=abc")
				.contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();

		payments.verify(postRequestedFor(urlEqualTo("/api/payments/webhook"))
				.withHeader("Stripe-Signature", equalTo("t=1,v1=abc")).withRequestBody(equalTo(body)));
	}

	@Test
	void signUpGoesToTheAuthService() {
		auth.stubFor(post("/api/users").withRequestBody(equalToJson("{\"a\":1}"))
				.willReturn(aResponse().withStatus(201)));

		ResponseEntity<String> response = client.post().uri("/api/users")
				.contentType(MediaType.APPLICATION_JSON).body("{\"a\":1}").retrieve().toEntity(String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
	}

	@Test
	void loginPagesGoToTheAuthServiceWithTheAddressTheBrowserUsed() {
		auth.stubFor(get("/login").willReturn(ok("login page")));
		auth.stubFor(get("/.well-known/openid-configuration").willReturn(ok("discovery")));

		assertThat(fetch("/login").getBody()).isEqualTo("login page");
		assertThat(fetch("/.well-known/openid-configuration").getBody()).isEqualTo("discovery");
		auth.verify(getRequestedFor(urlEqualTo("/login")).withHeader("Host", equalTo("localhost:" + port)));
	}

	@Test
	void serviceErrorsPassThroughUnchanged() {
		orders.stubFor(get("/api/orders/9").willReturn(aResponse().withStatus(404)
				.withHeader("Content-Type", "application/problem+json").withBody("{\"detail\":\"from orders\"}")));

		ResponseEntity<String> response = fetchLoggedIn("/api/orders/9");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(response.getBody()).contains("from orders");
	}

	@Test
	void unreachableOrSlowServiceGives503ProblemDetail() {
		catalog.stubFor(get("/api/products/down")
				.willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
		catalog.stubFor(get("/api/products/slow").willReturn(ok().withFixedDelay(3000)));

		for (String path : new String[] {"/api/products/down", "/api/products/slow"}) {
			ResponseEntity<String> response = fetch(path);
			assertThat(response.getStatusCode()).as(path).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
			assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		}
	}

	@Test
	void validCorrelationIdIsKeptAndPassedOnWithTheTrace() {
		catalog.stubFor(get("/api/products/kept").willReturn(ok()));

		ResponseEntity<String> response = client.get().uri("/api/products/kept")
				.header("correlation-id", "checkout-42").retrieve().toEntity(String.class);

		assertThat(response.getHeaders().get("correlation-id")).containsExactly("checkout-42");
		catalog.verify(getRequestedFor(urlEqualTo("/api/products/kept"))
				.withHeader("correlation-id", equalTo("checkout-42"))
				.withHeader("traceparent", matching("00-[0-9a-f]{32}-[0-9a-f]{16}-0[13]")));
	}

	@Test
	void clientCannotChooseTheTraceOrTurnItOff() {
		catalog.stubFor(get("/api/products/traced").willReturn(ok()));
		String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";

		client.get().uri("/api/products/traced")
				.header("traceparent", "00-" + traceId + "-00f067aa0ba902b7-00")
				.header("b3", traceId + "-00f067aa0ba902b7-0").retrieve().toBodilessEntity();

		catalog.verify(getRequestedFor(urlEqualTo("/api/products/traced"))
				.withoutHeader("b3")
				.withHeader("traceparent", notContaining(traceId).and(matching(".*-0[13]"))));
	}

	@Test
	void missingOrInvalidCorrelationIdIsReplaced() {
		catalog.stubFor(get("/api/products/new").willReturn(ok()));

		for (String given : new String[] {"", "has spaces", "x".repeat(65)}) {
			ResponseEntity<String> response = client.get().uri("/api/products/new")
					.header("correlation-id", given)
					.header("baggage", "correlation-id=smuggled,other=value").retrieve().toEntity(String.class);

			String id = response.getHeaders().getFirst("correlation-id");
			assertThat(id).hasSize(36).isNotEqualTo(given);
			catalog.verify(getRequestedFor(urlEqualTo("/api/products/new"))
					.withHeader("correlation-id", equalTo(id))
					.withHeader("baggage", notContaining("smuggled").and(notContaining("other"))));
		}
	}

	@Test
	void anythingElseIsNotRouted() {
		assertThat(fetchLoggedIn("/api/payments").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	private ResponseEntity<String> fetchLoggedIn(String path) {
		return client.get().uri(path).header("Authorization", "Bearer " + TestTokens.valid("ana"))
				.retrieve().toEntity(String.class);
	}

	private ResponseEntity<String> fetch(String path) {
		return client.get().uri(path).retrieve().toEntity(String.class);
	}

}
