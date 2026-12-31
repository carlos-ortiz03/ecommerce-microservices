package com.carlosortiz.ecommerce.gateway;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

// The settings docker-compose.prod.yml uses, with this test in the place of Caddy
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = {"management.tracing.export.otlp.enabled=false", "rate-limit.requests-per-minute=3",
				"server.forward-headers-strategy=native", "server.tomcat.remoteip.internal-proxies=127.0.0.1/32, ::1/128"})
class BehindProxyIT {

	@RegisterExtension
	static WireMockExtension services = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort().http2PlainDisabled(true)).build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("CATALOG_SERVICE_URL", services::baseUrl);
		registry.add("AUTH_SERVICE_URL", services::baseUrl);
	}

	@LocalServerPort
	private int port;

	@LocalManagementPort
	private int managementPort;

	@BeforeEach
	void setUp() {
		services.stubFor(any(anyUrl()).willReturn(ok()));
	}

	@Test
	void eachVisitorHasTheirOwnLimit() {
		for (int i = 0; i < 3; i++) {
			assertThat(getProducts("203.0.113.1")).isEqualTo(HttpStatus.OK);
		}

		assertThat(getProducts("203.0.113.1")).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
		assertThat(getProducts("203.0.113.2")).isEqualTo(HttpStatus.OK);
	}

	@Test
	void onlyTheAddressTheProxyAddedCounts() {
		for (int i = 0; i < 3; i++) {
			assertThat(getProducts("198.51.100." + i + ", 203.0.113.3")).isEqualTo(HttpStatus.OK);
		}

		assertThat(getProducts("198.51.100.9, 203.0.113.3")).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
	}

	@Test
	void servicesLearnThatTheBrowserUsedHttps() {
		client(port).get().uri("/login").header("X-Forwarded-For", "203.0.113.4").header("X-Forwarded-Proto", "https")
				.header("X-Forwarded-Prefix", "/made-up").retrieve().toBodilessEntity();

		services.verify(getRequestedFor(urlEqualTo("/login"))
				.withHeader("X-Forwarded-Proto", equalTo("https"))
				.withHeader("X-Forwarded-For", equalTo("203.0.113.4"))
				.withoutHeader("X-Forwarded-Prefix"));
	}

	@Test
	void metricsAreOnlyOnThePrivatePort() {
		assertThat(status(port, "/actuator/prometheus")).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(status(port, "/actuator/health")).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(status(managementPort, "/actuator/health")).isEqualTo(HttpStatus.OK);
	}

	private HttpStatusCode getProducts(String forwardedFor) {
		return client(port).get().uri("/api/products").header("X-Forwarded-For", forwardedFor)
				.retrieve().toBodilessEntity().getStatusCode();
	}

	private static HttpStatusCode status(int port, String path) {
		return client(port).get().uri(path).retrieve().toBodilessEntity().getStatusCode();
	}

	private static RestClient client(int port) {
		return RestClient.builder().baseUrl("http://localhost:" + port)
				.defaultStatusHandler(status -> true, (request, response) -> {
				}).build();
	}

}
