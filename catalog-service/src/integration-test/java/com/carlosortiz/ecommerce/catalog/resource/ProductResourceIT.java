package com.carlosortiz.ecommerce.catalog.resource;

import com.carlosortiz.ecommerce.catalog.TestcontainersConfiguration;
import com.carlosortiz.ecommerce.catalog.model.ProductResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the whole app on a random port against a real Postgres (Testcontainers),
 * then calls the API over HTTP exactly like a client would.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductResourceIT {

	private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT =
			new ParameterizedTypeReference<>() {
			};

	@LocalServerPort
	private int port;

	private RestClient client;

	@BeforeEach
	void setUp() {
		client = RestClient.builder()
				.baseUrl("http://localhost:" + port + "/api/products")
				// Return 4xx/5xx responses to the test instead of throwing, so we can assert on them
				.defaultStatusHandler(status -> true, (request, response) -> {
				})
				.build();
	}

	@Test
	void createThenGetReturnsTheSameProduct() {
		String sku = uniqueSku();

		ResponseEntity<ProductResponse> created = create(sku, "19.99", 50);

		assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		ProductResponse body = created.getBody();
		assertThat(body.id()).isNotNull();
		assertThat(created.getHeaders().getLocation()).hasPath("/api/products/" + body.id());

		ResponseEntity<ProductResponse> fetched = client.get().uri("/{id}", body.id())
				.retrieve().toEntity(ProductResponse.class);

		assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(fetched.getBody().sku()).isEqualTo(sku);
		assertThat(fetched.getBody().price()).isEqualByComparingTo("19.99");
		assertThat(fetched.getBody().stock()).isEqualTo(50);
	}

	@Test
	void updateChangesFieldsAndTimestamp() {
		ProductResponse original = create(uniqueSku(), "10.00", 5).getBody();

		ResponseEntity<ProductResponse> updated = client.put().uri("/{id}", original.id())
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("name", "Renamed", "price", new BigDecimal("12.50"), "stock", 3, "version", original.version()))
				.retrieve().toEntity(ProductResponse.class);

		assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(updated.getBody().name()).isEqualTo("Renamed");
		assertThat(updated.getBody().price()).isEqualByComparingTo("12.50");
		assertThat(updated.getBody().stock()).isEqualTo(3);
		assertThat(updated.getBody().sku()).isEqualTo(original.sku());
		assertThat(updated.getBody().updatedAt()).isAfter(original.updatedAt());
		assertThat(updated.getBody().version()).isEqualTo(original.version() + 1);
	}

	@Test
	void updateBasedOnAStaleVersionIsRejected() {
		ProductResponse original = create(uniqueSku(), "10.00", 5).getBody();
		// First client updates successfully, which bumps the version
		update(original.id(), 4, original.version());

		// Second client still holds the original version, so its write would overwrite the first one
		ResponseEntity<Map<String, Object>> stale = update(original.id(), 1, original.version());

		assertThat(stale.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		ProductResponse current = client.get().uri("/{id}", original.id()).retrieve().body(ProductResponse.class);
		assertThat(current.stock()).isEqualTo(4);
	}

	@Test
	void priceIsAlwaysReturnedWithTwoDecimals() {
		// Read the raw JSON: parsing into a Map would turn 5.00 into the double 5.0
		ResponseEntity<String> created = client.post()
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("sku", uniqueSku(), "name", "Whole price", "price", 5, "stock", 1))
				.retrieve().toEntity(String.class);

		assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(created.getBody()).contains("\"price\":5.00");
	}

	@Test
	@SuppressWarnings("unchecked")
	void listReturnsAPageContainingCreatedProducts() {
		String sku = uniqueSku();
		create(sku, "5.00", 1);

		ResponseEntity<Map<String, Object>> page = client.get().uri("?size=100")
				.retrieve().toEntity(JSON_OBJECT);

		assertThat(page.getStatusCode()).isEqualTo(HttpStatus.OK);
		List<Map<String, Object>> content = (List<Map<String, Object>>) page.getBody().get("content");
		assertThat(content).extracting(product -> product.get("sku")).contains(sku);
		assertThat(page.getBody()).containsKey("page");
	}

	@Test
	void deleteRemovesTheProduct() {
		UUID id = create(uniqueSku(), "1.00", 1).getBody().id();

		ResponseEntity<Void> deleted = client.delete().uri("/{id}", id).retrieve().toBodilessEntity();
		assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

		ResponseEntity<Map<String, Object>> missing = client.get().uri("/{id}", id)
				.retrieve().toEntity(JSON_OBJECT);
		assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(missing.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(missing.getBody()).containsEntry("status", 404);
	}

	@Test
	void duplicateSkuIsRejectedWithConflict() {
		String sku = uniqueSku();
		create(sku, "1.00", 1);

		ResponseEntity<Map<String, Object>> duplicate = client.post()
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("sku", sku, "name", "Duplicate", "price", BigDecimal.ONE, "stock", 1))
				.retrieve().toEntity(JSON_OBJECT);

		assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat((String) duplicate.getBody().get("detail")).contains(sku);
	}

	@Test
	@SuppressWarnings("unchecked")
	void invalidRequestListsEachRejectedField() {
		ResponseEntity<Map<String, Object>> response = client.post()
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("sku", "", "name", "Bad", "price", new BigDecimal("-1"), "stock", -5))
				.retrieve().toEntity(JSON_OBJECT);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		Map<String, String> errors = (Map<String, String>) response.getBody().get("errors");
		assertThat(errors).containsOnlyKeys("sku", "price", "stock");
	}

	@Test
	@SuppressWarnings("unchecked")
	void malformedFieldValuesAreRejected() {
		ResponseEntity<Map<String, Object>> lowercaseSku = client.post()
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("sku", "mug-wht", "name", "Mug", "price", BigDecimal.ONE, "stock", 1))
				.retrieve().toEntity(JSON_OBJECT);
		assertThat(lowercaseSku.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat((Map<String, String>) lowercaseSku.getBody().get("errors")).containsKey("sku");

		ResponseEntity<Map<String, Object>> fractionalStock = client.post()
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("sku", uniqueSku(), "name", "Mug", "price", BigDecimal.ONE, "stock", 2.9))
				.retrieve().toEntity(JSON_OBJECT);
		assertThat(fractionalStock.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

		ResponseEntity<Map<String, Object>> missingStock = client.post()
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("sku", uniqueSku(), "name", "Mug", "price", BigDecimal.ONE))
				.retrieve().toEntity(JSON_OBJECT);
		assertThat(missingStock.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat((Map<String, String>) missingStock.getBody().get("errors")).containsKey("stock");

		ResponseEntity<Map<String, Object>> nulInName = client.post()
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("sku", uniqueSku(), "name", "Bad\u0000Name", "price", BigDecimal.ONE, "stock", 1))
				.retrieve().toEntity(JSON_OBJECT);
		assertThat(nulInName.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void badPagingParametersReturn400NotServerError() {
		assertThat(client.get().uri("?sort=nope").retrieve().toEntity(JSON_OBJECT).getStatusCode())
				.isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(client.get().uri("?page=2000000000&size=2000").retrieve().toEntity(JSON_OBJECT).getStatusCode())
				.isEqualTo(HttpStatus.BAD_REQUEST);
	}

	private ResponseEntity<Map<String, Object>> update(UUID id, int stock, long version) {
		return client.put().uri("/{id}", id)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("name", "Updated", "price", BigDecimal.TEN, "stock", stock, "version", version))
				.retrieve().toEntity(JSON_OBJECT);
	}

	private ResponseEntity<ProductResponse> create(String sku, String price, int stock) {
		return client.post()
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("sku", sku, "name", "Product " + sku, "price", new BigDecimal(price), "stock", stock))
				.retrieve().toEntity(ProductResponse.class);
	}

	// Tests share one database, so each test uses its own SKU to stay independent
	private static String uniqueSku() {
		return "TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
	}

}
