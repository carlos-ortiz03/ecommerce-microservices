package com.carlosortiz.ecommerce.catalog.resource;

import com.carlosortiz.ecommerce.catalog.TestTokens;
import com.carlosortiz.ecommerce.catalog.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "AUTH_SERVICE_URL=http://localhost:1")
class AuthServiceDownIT {

	@LocalServerPort
	private int port;

	@Test
	void changesGive503ButReadingStillWorks() {
		RestClient client = RestClient.builder().baseUrl("http://localhost:" + port + "/api/products")
				.defaultStatusHandler(status -> true, (request, response) -> {
				}).build();

		ResponseEntity<String> change = client.delete().uri("/{id}", UUID.randomUUID())
				.headers(headers -> headers.setBearerAuth(TestTokens.withRole("ADMIN")))
				.retrieve().toEntity(String.class);

		assertThat(change.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(change.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(client.get().retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.OK);
	}

}
