package com.carlosortiz.ecommerce.gateway;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Date;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "management.tracing.export.otlp.enabled=false")
class GatewaySecurityIT {

	@RegisterExtension
	static WireMockExtension services = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().http2PlainDisabled(true)).build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("CATALOG_SERVICE_URL", services::baseUrl);
		registry.add("ORDER_SERVICE_URL", services::baseUrl);
		registry.add("PAYMENT_SERVICE_URL", services::baseUrl);
		registry.add("AUTH_SERVICE_URL", services::baseUrl);
	}

	@LocalServerPort
	private int port;

	private RestClient client;

	@BeforeEach
	void setUp() {
		services.stubFor(any(anyUrl()).willReturn(ok("reached")));
		TestTokens.publishKeys(services);
		client = RestClient.builder().baseUrl("http://localhost:" + port)
				.defaultStatusHandler(status -> true, (request, response) -> {
				}).build();
	}

	@Test
	void browsingAndSigningUpNeedNoToken() {
		assertThat(call(HttpMethod.GET, "/api/styles", null).getBody()).isEqualTo("reached");
		assertThat(call(HttpMethod.GET, "/api/products", null).getBody()).isEqualTo("reached");
		assertThat(call(HttpMethod.GET, "/api/products/1", null).getBody()).isEqualTo("reached");
		assertThat(call(HttpMethod.GET, "/login/oauth2/code/google", null).getStatusCode().value()).isNotEqualTo(401);
		assertThat(call(HttpMethod.POST, "/api/users", null).getBody()).isEqualTo("reached");
	}

	@Test
	void onlyPostingToTheWebhookNeedsNoToken() {
		assertThat(call(HttpMethod.POST, "/api/payments/webhook", null).getBody()).isEqualTo("reached");
		assertRejected("reading the webhook", call(HttpMethod.GET, "/api/payments/webhook", null));
		assertRejected("other payment paths", call(HttpMethod.POST, "/api/payments", null));
	}

	@Test
	void everythingElseNeedsATokenAndNeverReachesAServiceWithoutOne() {
		Map<String, HttpMethod> requests = Map.of("/api/orders", HttpMethod.POST, "/api/orders/1", HttpMethod.GET,
				"/api/admin/orders", HttpMethod.GET,
				"/api/styles", HttpMethod.POST, "/api/products/2", HttpMethod.PUT, "/api/products/1", HttpMethod.DELETE, "/api/users/1", HttpMethod.GET,
				"/api/unknown", HttpMethod.GET);

		requests.forEach((path, method) -> assertRejected(path, call(method, path, null)));

		services.verify(0, anyRequestedFor(urlPathMatching("/api/.*")));
	}

	@Test
	void aValidTokenIsAccepted() {
		assertThat(call(HttpMethod.GET, "/api/orders/1", TestTokens.valid("ana")).getBody()).isEqualTo("reached");
	}

	@Test
	void badTokensAreRejected() {
		String valid = TestTokens.valid("ana");
		String[] parts = valid.split("\\.");
		String otherPayload = TestTokens.valid("ben").split("\\.")[1];

		assertRejected("not a JWT", call(HttpMethod.GET, "/api/orders/1", "nonsense"));
		assertRejected("changed content",
				call(HttpMethod.GET, "/api/orders/1", parts[0] + "." + otherPayload + "." + parts[2]));
		assertRejected("another key", call(HttpMethod.GET, "/api/orders/1", TestTokens.signedByAnotherKey()));
		assertRejected("expired", call(HttpMethod.GET, "/api/orders/1",
				TestTokens.with(claims -> claims.expirationTime(Date.from(Instant.now().minusSeconds(120))))));
		assertRejected("another issuer", call(HttpMethod.GET, "/api/orders/1",
				TestTokens.with(claims -> claims.issuer("https://evil.example"))));
		assertRejected("an ID token", call(HttpMethod.GET, "/api/orders/1",
				TestTokens.with(claims -> claims.audience("web-app"))));
	}

	private void assertRejected(String description, ResponseEntity<String> response) {
		assertThat(response.getStatusCode()).as(description).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(response.getHeaders().getFirst("WWW-Authenticate")).startsWith("Bearer");
		assertThat(response.getHeaders().getFirst("correlation-id")).isNotBlank();
		assertThat(response.getBody()).contains("A valid access token is required");
	}

	private ResponseEntity<String> call(HttpMethod method, String path, String token) {
		return client.method(method).uri(path).headers(headers -> {
			if (token != null) {
				headers.setBearerAuth(token);
			}
		}).retrieve().toEntity(String.class);
	}

}
