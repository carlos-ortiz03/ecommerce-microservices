package com.carlosortiz.ecommerce.order.resource;

import com.carlosortiz.ecommerce.order.TestTokens;
import com.carlosortiz.ecommerce.order.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import java.util.UUID;

import static io.restassured.RestAssured.given;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "AUTH_SERVICE_URL=http://localhost:1")
class AuthServiceDownIT {

	@LocalServerPort
	private int port;

	@Test
	void tokenThatCannotBeCheckedGives503() {
		given().port(port).auth().oauth2(TestTokens.of(UUID.randomUUID())).get("/api/orders").then()
				.statusCode(503)
				.contentType("application/problem+json");
	}

}
