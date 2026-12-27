package com.carlosortiz.ecommerce.gateway;

import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutingIT {

	// Fake services speak HTTP/1.1 only, like the real ones; WireMock's HTTP/2 upgrade breaks POST bodies
	@RegisterExtension
	static WireMockExtension catalog = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().http2PlainDisabled(true)).build();

	@RegisterExtension
	static WireMockExtension orders = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().http2PlainDisabled(true)).build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("CATALOG_SERVICE_URL", catalog::baseUrl);
		registry.add("ORDER_SERVICE_URL", orders::baseUrl);
		registry.add("spring.http.clients.read-timeout", () -> "500ms");
	}

	@LocalServerPort
	private int port;

	private RestClient client;

	@BeforeEach
	void setUp() {
		client = RestClient.builder().baseUrl("http://localhost:" + port)
				.defaultStatusHandler(status -> true, (request, response) -> {
				}).build();
	}

	@Test
	void productRequestsGoToTheCatalogWithTheirQuery() {
		catalog.stubFor(get("/api/products?size=5").willReturn(ok("list")));
		catalog.stubFor(get("/api/products/1").willReturn(ok("one")));

		assertThat(fetch("/api/products?size=5").getBody()).isEqualTo("list");
		assertThat(fetch("/api/products/1").getBody()).isEqualTo("one");
	}

	@Test
	void orderRequestsGoToTheOrderServiceWithTheirBody() {
		orders.stubFor(post("/api/orders").withRequestBody(equalToJson("{\"a\":1}"))
				.willReturn(aResponse().withStatus(201).withHeader("Location", "/api/orders/7")));

		ResponseEntity<String> response = client.post().uri("/api/orders")
				.contentType(MediaType.APPLICATION_JSON).body("{\"a\":1}").retrieve().toEntity(String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getHeaders().getFirst("Location")).isEqualTo("/api/orders/7");
	}

	@Test
	void serviceErrorsPassThroughUnchanged() {
		orders.stubFor(get("/api/orders/9").willReturn(aResponse().withStatus(404)
				.withHeader("Content-Type", "application/problem+json").withBody("{\"detail\":\"from orders\"}")));

		ResponseEntity<String> response = fetch("/api/orders/9");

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
	void anythingElseIsNotRouted() {
		assertThat(fetch("/api/payments").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	private ResponseEntity<String> fetch(String path) {
		return client.get().uri(path).retrieve().toEntity(String.class);
	}

}
