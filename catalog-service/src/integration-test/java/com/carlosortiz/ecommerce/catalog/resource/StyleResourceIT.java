package com.carlosortiz.ecommerce.catalog.resource;

import com.carlosortiz.ecommerce.catalog.TestTokens;
import com.carlosortiz.ecommerce.catalog.TestcontainersConfiguration;
import com.carlosortiz.ecommerce.catalog.model.Size;
import com.carlosortiz.ecommerce.catalog.model.StyleResponse;
import com.carlosortiz.ecommerce.catalog.model.StyleResponse.SizeInStock;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StyleResourceIT {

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
				.baseUrl("http://localhost:" + port + "/api/styles")
				.defaultStatusHandler(status -> true, (request, response) -> {
				})
				.build();
	}

	@Test
	void createThenGetReturnsTheStyleWithItsSizesInWearingOrder() {
		String code = uniqueCode();

		ResponseEntity<StyleResponse> created = client.post().contentType(MediaType.APPLICATION_JSON)
				.body(style(code, "18.00", size(code, "XL", 3), size(code, "S", 1), size(code, "M", 2)))
				.retrieve().toEntity(StyleResponse.class);

		assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		UUID id = created.getBody().id();
		assertThat(created.getHeaders().getLocation()).isEqualTo(URI.create("/api/styles/" + id));
		StyleResponse fetched = read(id);
		assertThat(fetched.name()).isEqualTo("Shirt " + code);
		assertThat(fetched.sizes()).extracting(SizeInStock::size).containsExactly(Size.S, Size.M, Size.XL);
		assertThat(fetched.sizes()).extracting(SizeInStock::stock).containsExactly(1, 2, 3);
	}

	@Test
	void updateChangesNameAndPriceButNeverStock() {
		StyleResponse original = create("10.00");

		ResponseEntity<Map<String, Object>> updated = update(original.id(), "12.50", original.version());

		assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
		StyleResponse current = read(original.id());
		assertThat(current.name()).isEqualTo("Renamed");
		assertThat(current.price()).isEqualByComparingTo("12.50");
		assertThat(current.version()).isEqualTo(original.version() + 1);
		assertThat(current.sizes()).isEqualTo(original.sizes());
	}

	@Test
	void updateBasedOnAStaleVersionIsRejected() {
		StyleResponse original = create("10.00");
		update(original.id(), "11.00", original.version());

		assertThat(update(original.id(), "1.00", original.version()).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(read(original.id()).price()).isEqualByComparingTo("11.00");
	}

	@Test
	void aSizeCanBeAddedOnlyOnce() {
		StyleResponse style = create("10.00");

		assertThat(addSize(style.id(), size(uniqueCode(), "L", 4)).getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(addSize(style.id(), size(uniqueCode(), "L", 4)).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

		assertThat(read(style.id()).sizes()).extracting(SizeInStock::size).containsExactly(Size.M, Size.L);
	}

	@Test
	void addingASizeDoesNotMakeAnOpenEditOutdated() {
		StyleResponse opened = create("10.00");
		addSize(opened.id(), size(uniqueCode(), "L", 4));

		assertThat(update(opened.id(), "12.00", opened.version()).getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	void duplicateSkuSavesNothing() {
		String taken = create("1.00").sizes().getFirst().sku();
		String code = uniqueCode();
		Map<String, Object> fresh = size(code, "S", 1);

		ResponseEntity<Map<String, Object>> duplicate = post(style(code, "1.00", fresh,
				Map.of("sku", taken, "size", "M", "stock", 1)));

		assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat((String) duplicate.getBody().get("detail")).contains(taken);
		assertThat(post(style(code, "1.00", fresh)).getStatusCode()).isEqualTo(HttpStatus.CREATED);
	}

	@Test
	void deleteRemovesTheStyleAndItsSizes() {
		StyleResponse style = create("1.00");

		assertThat(client.delete().uri("/{id}", style.id()).retrieve().toBodilessEntity().getStatusCode())
				.isEqualTo(HttpStatus.NO_CONTENT);

		assertThat(visitor.get().uri("/{id}", style.id()).retrieve().toEntity(JSON_OBJECT).getStatusCode())
				.isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(visitor.get().uri(URI.create("http://localhost:" + port + "/api/products/"
				+ style.sizes().getFirst().productId())).retrieve().toEntity(JSON_OBJECT).getStatusCode())
				.isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void priceIsAlwaysReturnedWithTwoDecimals() {
		String code = uniqueCode();

		assertThat(client.post().contentType(MediaType.APPLICATION_JSON).body(style(code, "5", size(code, "M", 1)))
				.retrieve().body(String.class)).contains("\"price\":5.00");
	}

	@Test
	void invalidStylesAreRejected() {
		String code = uniqueCode();
		List<Map<String, Object>> invalid = List.of(
				style("", "-1", size(code, "M", 1)),
				style(code, "1.00"),
				style(code, "1.00", size(code, "M", -5)),
				style(code, "1.00", size(code, "HUGE", 1)),
				style(code, "1.00", Map.of("sku", "tee-m", "size", "M", "stock", 1)),
				style(code, "1.00", Map.of("sku", code, "size", "M")),
				style("Bad\u0000Name", "1.00", size(code, "M", 1)));

		assertThat(invalid).allSatisfy(body -> assertThat(post(body).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	@SuppressWarnings("unchecked")
	void anyoneCanListStyles() {
		StyleResponse style = create("1.00");

		ResponseEntity<Map<String, Object>> page = visitor.get().uri("?size=100").retrieve().toEntity(JSON_OBJECT);

		assertThat(page.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat((List<Map<String, Object>>) page.getBody().get("content"))
				.extracting(found -> found.get("id")).contains(style.id().toString());
	}

	@Test
	void onlyAdminsCanChangeStyles() {
		assertChangesAreRejected(loggedIn(TestTokens.withRole("CUSTOMER")), HttpStatus.FORBIDDEN);
		assertChangesAreRejected(visitor, HttpStatus.UNAUTHORIZED);
	}

	private void assertChangesAreRejected(RestClient caller, HttpStatus expected) {
		StyleResponse style = create("1.00");
		String code = uniqueCode();

		assertThat(List.of(
				caller.post().contentType(MediaType.APPLICATION_JSON).body(style(code, "1.00", size(code, "M", 1)))
						.retrieve().toEntity(JSON_OBJECT),
				caller.post().uri("/{id}/sizes", style.id()).contentType(MediaType.APPLICATION_JSON)
						.body(size(code, "L", 1)).retrieve().toEntity(JSON_OBJECT),
				caller.put().uri("/{id}", style.id()).contentType(MediaType.APPLICATION_JSON)
						.body(Map.of("name", "Changed", "price", BigDecimal.TEN, "version", style.version()))
						.retrieve().toEntity(JSON_OBJECT),
				caller.delete().uri("/{id}", style.id()).retrieve().toEntity(JSON_OBJECT)))
				.allSatisfy(response -> assertThat(response.getStatusCode()).isEqualTo(expected));
		assertThat(read(style.id())).isEqualTo(style);
	}

	private StyleResponse read(UUID id) {
		return visitor.get().uri("/{id}", id).retrieve().body(StyleResponse.class);
	}

	private StyleResponse create(String price) {
		String code = uniqueCode();
		return read(UUID.fromString((String) post(style(code, price, size(code, "M", 2))).getBody().get("id")));
	}

	private ResponseEntity<Map<String, Object>> post(Map<String, Object> style) {
		return client.post().contentType(MediaType.APPLICATION_JSON).body(style).retrieve().toEntity(JSON_OBJECT);
	}

	private ResponseEntity<Map<String, Object>> addSize(UUID id, Map<String, Object> size) {
		return client.post().uri("/{id}/sizes", id).contentType(MediaType.APPLICATION_JSON).body(size)
				.retrieve().toEntity(JSON_OBJECT);
	}

	private ResponseEntity<Map<String, Object>> update(UUID id, String price, long version) {
		return client.put().uri("/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("name", "Renamed", "price", new BigDecimal(price), "version", version))
				.retrieve().toEntity(JSON_OBJECT);
	}

	@SafeVarargs
	private static Map<String, Object> style(String code, String price, Map<String, Object>... sizes) {
		return Map.of("name", code.isEmpty() ? "" : "Shirt " + code, "price", new BigDecimal(price), "sizes", List.of(sizes));
	}

	private static Map<String, Object> size(String code, String size, int stock) {
		return Map.of("sku", code + "-" + size, "size", size, "stock", stock);
	}

	private static String uniqueCode() {
		return "TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
	}

}
