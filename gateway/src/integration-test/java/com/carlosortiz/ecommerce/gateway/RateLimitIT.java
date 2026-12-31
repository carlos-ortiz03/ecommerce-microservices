package com.carlosortiz.ecommerce.gateway;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import java.net.URI;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

// Every test here needs fresh counters or keys, so each starts its own gateway
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {"management.tracing.export.otlp.enabled=false", "rate-limit.requests-per-minute=3",
				"rate-limit.credential-attempts-per-minute=2",
				// The server's settings, seen by a caller that is neither Caddy nor the frontend
				"server.forward-headers-strategy=native", "server.tomcat.remoteip.internal-proxies=172.30.0.10/32"})
class RateLimitIT {

	@RegisterExtension
	static WireMockExtension services = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().http2PlainDisabled(true)).build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("CATALOG_SERVICE_URL", services::baseUrl);
		registry.add("ORDER_SERVICE_URL", services::baseUrl);
		registry.add("AUTH_SERVICE_URL", services::baseUrl);
	}

	@LocalServerPort
	private int port;

	private RestClient client;

	@BeforeEach
	void setUp() {
		services.stubFor(any(anyUrl()).willReturn(ok()));
		TestTokens.publishKeys(services);
		client = RestClient.builder().baseUrl("http://localhost:" + port)
				.defaultStatusHandler(status -> true, (request, response) -> {
				}).build();
	}

	@Test
	void eachUserHasTheirOwnLimit() {
		String ana = TestTokens.valid("ana");
		for (int i = 0; i < 3; i++) {
			assertThat(getOrder(ana).getStatusCode()).isEqualTo(HttpStatus.OK);
		}

		assertLimited(getOrder(ana));
		assertThat(getOrder(TestTokens.valid("ben")).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void anonymousCallersAreLimitedByAddressWhateverTheyClaim() {
		for (int i = 0; i < 3; i++) {
			assertThat(getProducts("10.0.0." + i).getStatusCode()).isEqualTo(HttpStatus.OK);
		}

		assertLimited(getProducts("10.0.0.99"));
	}

	@Test
	void loginAndSignUpShareAStricterLimit() {
		assertThat(post("/login").getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(post("/api/users").getStatusCode()).isEqualTo(HttpStatus.OK);

		assertLimited(post("/login"));
		assertThat(getProducts("10.0.0.1").getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void encodingThePathDoesNotAvoidTheStricterLimit() {
		assertThat(post("/%6Cogin").getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(post("/api/%75sers").getStatusCode()).isEqualTo(HttpStatus.OK);

		assertLimited(post("/%6Cogin"));
	}

	@Test
	void unreachableAuthServiceGives503() {
		services.stubFor(get("/oauth2/jwks").willReturn(serverError()));

		ResponseEntity<String> response = getOrder(TestTokens.valid("ana"));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
	}

	private void assertLimited(ResponseEntity<String> response) {
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(Integer.parseInt(response.getHeaders().getFirst("Retry-After"))).isBetween(1, 31);
	}

	private ResponseEntity<String> getOrder(String token) {
		return client.get().uri("/api/orders/1").headers(headers -> headers.setBearerAuth(token))
				.retrieve().toEntity(String.class);
	}

	private ResponseEntity<String> getProducts(String forwardedFor) {
		return client.get().uri("/api/products").header("X-Forwarded-For", forwardedFor)
				.retrieve().toEntity(String.class);
	}

	private ResponseEntity<String> post(String path) {
		return client.post().uri(URI.create("http://localhost:" + port + path)).retrieve().toEntity(String.class);
	}

}
