package com.carlosortiz.ecommerce.catalog.resource;

import com.carlosortiz.ecommerce.catalog.TestTokens;
import com.carlosortiz.ecommerce.catalog.TestcontainersConfiguration;
import com.carlosortiz.ecommerce.catalog.model.ProductResponse;
import com.carlosortiz.ecommerce.catalog.model.Size;
import com.carlosortiz.ecommerce.catalog.model.StyleResponse;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductResourceIT {

	private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT =
			new ParameterizedTypeReference<>() {
			};

	@RegisterExtension
	static WireMockExtension auth = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("AUTH_SERVICE_URL", auth::baseUrl);
	}

	@LocalServerPort
	private int port;

	private RestClient client;

	private RestClient visitor;

	@BeforeEach
	void setUp() {
		TestTokens.publishKeys(auth);
		visitor = visitor();
		client = loggedIn(TestTokens.withRole("ADMIN"));
	}

	private RestClient loggedIn(String token) {
		return visitor.mutate().defaultHeaders(headers -> headers.setBearerAuth(token)).build();
	}

	private RestClient visitor() {
		return RestClient.builder()
				.baseUrl("http://localhost:" + port + "/api/products")
				.defaultStatusHandler(status -> true, (request, response) -> {
				})
				.build();
	}

	@Test
	void eachSizeIsReadWithTheDetailsOfItsStyle() {
		String sku = uniqueSku();
		UUID id = create(sku, "19.99", 50).getBody().id();

		ProductResponse product = read(id);

		assertThat(product.sku()).isEqualTo(sku);
		assertThat(product.size()).isEqualTo(Size.M);
		assertThat(product.name()).isEqualTo("Shirt " + sku);
		assertThat(product.price()).isEqualByComparingTo("19.99");
		assertThat(product.stock()).isEqualTo(50);
	}

	@Test
	void updateChangesTheStockAndTimestamp() {
		ProductResponse original = create(uniqueSku(), "10.00", 5).getBody();

		assertThat(update(original.id(), 3, original.version()).getStatusCode()).isEqualTo(HttpStatus.OK);

		ProductResponse updated = read(original.id());
		assertThat(updated.stock()).isEqualTo(3);
		assertThat(updated.version()).isEqualTo(original.version() + 1);
		assertThat(updated.updatedAt()).isAfter(original.updatedAt());
	}

	@Test
	void missingNegativeOrFractionalStockIsRejected() {
		UUID id = create(uniqueSku(), "10.00", 5).getBody().id();

		for (Map<String, Object> body : List.<Map<String, Object>>of(Map.of("version", 0),
				Map.of("stock", -1, "version", 0), Map.of("stock", 2.9, "version", 0))) {
			assertThat(client.put().uri("/{id}", id).contentType(MediaType.APPLICATION_JSON).body(body)
					.retrieve().toEntity(JSON_OBJECT).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		}
	}

	@Test
	void updateBasedOnAStaleVersionIsRejected() {
		ProductResponse original = create(uniqueSku(), "10.00", 5).getBody();
		update(original.id(), 4, original.version());

		ResponseEntity<Map<String, Object>> stale = update(original.id(), 1, original.version());

		assertThat(stale.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		ProductResponse current = client.get().uri("/{id}", original.id()).retrieve().body(ProductResponse.class);
		assertThat(current.stock()).isEqualTo(4);
	}

	@Test
	void stockIsAddedAndRemovedFromWhateverIsThere() {
		UUID id = create(uniqueSku(), "10.00", 5).getBody().id();

		assertThat(changeStock(id, 20, UUID.randomUUID()).getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(changeStock(id, -3, UUID.randomUUID()).getBody()).containsEntry("stock", 22);

		assertThat(read(id).stock()).isEqualTo(22);
	}

	@Test
	void aRepeatedStockChangeIsAppliedOnce() {
		UUID id = create(uniqueSku(), "10.00", 5).getBody().id();
		UUID key = UUID.randomUUID();

		changeStock(id, 20, key);
		ResponseEntity<Map<String, Object>> repeated = changeStock(id, 20, key);

		assertThat(repeated.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(repeated.getBody()).containsEntry("stock", 25);
		assertThat(changeStock(id, 30, key).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(read(id).stock()).isEqualTo(25);
	}

	@Test
	void theSameStockChangeSentAtTheSameMomentIsAppliedOnce() throws Exception {
		UUID id = create(uniqueSku(), "10.00", 5).getBody().id();
		UUID key = UUID.randomUUID();

		try (ExecutorService callers = Executors.newFixedThreadPool(8)) {
			List<Callable<HttpStatusCode>> repeats = Collections.nCopies(8,
					() -> changeStock(id, 20, key).getStatusCode());
			for (Future<HttpStatusCode> answer : callers.invokeAll(repeats)) {
				assertThat(answer.get()).isEqualTo(HttpStatus.OK);
			}
		}

		assertThat(read(id).stock()).isEqualTo(25);
	}

	@Test
	void stockChangesAtTheSameMomentAllCount() {
		UUID id = create(uniqueSku(), "10.00", 0).getBody().id();

		try (ExecutorService callers = Executors.newFixedThreadPool(8)) {
			for (int i = 0; i < 20; i++) {
				callers.submit(() -> changeStock(id, 1, UUID.randomUUID()));
			}
		}

		assertThat(read(id).stock()).isEqualTo(20);
	}

	@Test
	void moreStockThanThereIsCannotBeRemoved() {
		UUID id = create(uniqueSku(), "10.00", 5).getBody().id();

		ResponseEntity<Map<String, Object>> response = changeStock(id, -6, UUID.randomUUID());

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
		assertThat(response.getBody()).containsEntry("detail", "Only 5 in stock, so 6 can't be removed");
		assertThat(read(id).stock()).isEqualTo(5);
	}

	@Test
	void stockChangesNeedAnAmountAKeyAndAnExistingProduct() {
		UUID id = create(uniqueSku(), "10.00", 5).getBody().id();

		assertThat(changeStock(id, 0, UUID.randomUUID()).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(changeStock(UUID.randomUUID(), 1, UUID.randomUUID()).getStatusCode())
				.isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(client.post().uri("/{id}/stock-changes", id).contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("change", 1)).retrieve().toEntity(JSON_OBJECT).getStatusCode())
				.isEqualTo(HttpStatus.BAD_REQUEST);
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
	void badPagingParametersReturn400NotServerError() {
		assertThat(client.get().uri("?sort=nope").retrieve().toEntity(JSON_OBJECT).getStatusCode())
				.isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(client.get().uri("?page=2000000000&size=2000").retrieve().toEntity(JSON_OBJECT).getStatusCode())
				.isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void anyoneCanReadProducts() {
		UUID id = create(uniqueSku(), "1.00", 1).getBody().id();

		assertThat(visitor.get().retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(visitor.get().uri("/{id}", id).retrieve().toBodilessEntity().getStatusCode())
				.isEqualTo(HttpStatus.OK);
	}

	@Test
	void customersCannotChangeProducts() {
		assertChangesAreRejected(loggedIn(TestTokens.withRole("CUSTOMER")), HttpStatus.FORBIDDEN);
		assertChangesAreRejected(loggedIn(TestTokens.with(claims -> { })), HttpStatus.FORBIDDEN);
	}

	@Test
	void changesWithoutAValidTokenAreRejected() {
		assertChangesAreRejected(visitor, HttpStatus.UNAUTHORIZED);
		assertChangesAreRejected(loggedIn(TestTokens.signedByAnotherKey()), HttpStatus.UNAUTHORIZED);
		assertChangesAreRejected(loggedIn(TestTokens.with(claims -> claims.audience("web-app")
				.claim("roles", List.of("ADMIN")))), HttpStatus.UNAUTHORIZED);
	}

	private void assertChangesAreRejected(RestClient caller, HttpStatus expected) {
		ProductResponse product = read(create(uniqueSku(), "1.00", 1).getBody().id());

		List<ResponseEntity<Map<String, Object>>> responses = List.of(
				caller.put().uri("/{id}", product.id()).contentType(MediaType.APPLICATION_JSON)
						.body(Map.of("stock", 9, "version", product.version()))
						.retrieve().toEntity(JSON_OBJECT),
				caller.post().uri("/{id}/stock-changes", product.id()).contentType(MediaType.APPLICATION_JSON)
						.header("Idempotency-Key", UUID.randomUUID().toString()).body(Map.of("change", 9))
						.retrieve().toEntity(JSON_OBJECT),
				caller.delete().uri("/{id}", product.id()).retrieve().toEntity(JSON_OBJECT));

		assertThat(responses).allSatisfy(response -> {
			assertThat(response.getStatusCode()).isEqualTo(expected);
			assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
			assertThat(response.getHeaders().getFirst("WWW-Authenticate")).startsWith("Bearer");
		});
		assertThat(read(product.id())).isEqualTo(product);
	}

	private ProductResponse read(UUID id) {
		return visitor.get().uri("/{id}", id).retrieve().body(ProductResponse.class);
	}

	private ResponseEntity<Map<String, Object>> update(UUID id, int stock, long version) {
		return client.put().uri("/{id}", id)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("stock", stock, "version", version))
				.retrieve().toEntity(JSON_OBJECT);
	}

	private ResponseEntity<Map<String, Object>> changeStock(UUID id, int change, UUID key) {
		return client.post().uri("/{id}/stock-changes", id)
				.header("Idempotency-Key", key.toString())
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("change", change))
				.retrieve().toEntity(JSON_OBJECT);
	}

	private ResponseEntity<ProductResponse> create(String sku, String price, int stock) {
		StyleResponse style = client.post().uri(URI.create("http://localhost:" + port + "/api/styles"))
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("name", "Shirt " + sku, "price", new BigDecimal(price),
						"sizes", List.of(Map.of("sku", sku, "size", "M", "stock", stock))))
				.retrieve().body(StyleResponse.class);
		return client.get().uri("/{id}", style.sizes().getFirst().productId()).retrieve().toEntity(ProductResponse.class);
	}

	private static String uniqueSku() {
		return "TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
	}

}
