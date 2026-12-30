package com.carlosortiz.ecommerce.catalog.resource;

import com.carlosortiz.ecommerce.catalog.TestTokens;
import com.carlosortiz.ecommerce.catalog.TestcontainersConfiguration;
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

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StyleImageResourceIT {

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

	private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 1, 2, 3};

	private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 1};

	@Test
	void anUploadedPhotoCanBeReadByAnyoneAndCachedForever() {
		StyleResponse style = create();
		assertThat(style.imageId()).isNull();

		UUID imageId = upload(style.id(), MediaType.IMAGE_JPEG, JPEG).getBody().imageId();

		assertThat(read(style.id()).imageId()).isEqualTo(imageId).isNotNull();
		ResponseEntity<byte[]> photo = photo(style.id(), imageId);
		assertThat(photo.getBody()).isEqualTo(JPEG);
		assertThat(photo.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
		assertThat(photo.getHeaders().getCacheControl()).contains("max-age=31536000", "immutable");
	}

	@Test
	void aNewPhotoReplacesTheOldOneAtANewAddress() {
		UUID id = create().id();
		UUID first = upload(id, MediaType.IMAGE_JPEG, JPEG).getBody().imageId();

		UUID second = upload(id, MediaType.IMAGE_PNG, PNG).getBody().imageId();

		assertThat(second).isNotEqualTo(first);
		assertThat(photo(id, first).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(photo(id, second).getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
	}

	@Test
	void aPhotoCanBeRemovedAndDisappearsWithItsShirt() {
		UUID id = create().id();
		upload(id, MediaType.IMAGE_JPEG, JPEG);
		StyleResponse removed = client.delete().uri("/{id}/image", id).retrieve().body(StyleResponse.class);
		assertThat(removed.imageId()).isNull();

		upload(id, MediaType.IMAGE_JPEG, JPEG);
		assertThat(client.delete().uri("/{id}", id).retrieve().toBodilessEntity().getStatusCode())
				.isEqualTo(HttpStatus.NO_CONTENT);
	}

	@Test
	void aNewPhotoDoesNotMakeAnOpenEditOutdated() {
		StyleResponse opened = create();

		assertThat(upload(opened.id(), MediaType.IMAGE_JPEG, JPEG).getBody().version()).isEqualTo(opened.version());
	}

	@Test
	void filesThatAreTooLargeOrNotPhotosAreRefused() {
		UUID id = create().id();
		byte[] html = "<script>alert(1)</script>".getBytes();
		byte[] large = Arrays.copyOf(JPEG, 2 * 1024 * 1024 + 1);

		assertThat(statusOf(id, MediaType.IMAGE_JPEG, html))
				.isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
		assertThat(statusOf(id, MediaType.TEXT_HTML, html))
				.isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
		assertThat(statusOf(id, MediaType.IMAGE_JPEG, large)).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
		assertThat(statusOf(UUID.randomUUID(), MediaType.IMAGE_JPEG, JPEG))
				.isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(read(id).imageId()).isNull();
	}

	@Test
	void onlyAdminsCanChangePhotos() {
		UUID id = create().id();
		RestClient customer = loggedIn(TestTokens.withRole("CUSTOMER"));

		assertThat(customer.put().uri("/{id}/image", id).contentType(MediaType.IMAGE_JPEG).body(JPEG)
				.retrieve().toEntity(JSON_OBJECT).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(customer.delete().uri("/{id}/image", id).retrieve().toEntity(JSON_OBJECT).getStatusCode())
				.isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(visitor.put().uri("/{id}/image", id).contentType(MediaType.IMAGE_JPEG).body(JPEG)
				.retrieve().toEntity(JSON_OBJECT).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(read(id).imageId()).isNull();
	}

	private HttpStatusCode statusOf(UUID id, MediaType type, byte[] content) {
		return client.put().uri("/{id}/image", id).contentType(type).body(content)
				.retrieve().toEntity(JSON_OBJECT).getStatusCode();
	}

	private ResponseEntity<StyleResponse> upload(UUID id, MediaType type, byte[] content) {
		return client.put().uri("/{id}/image", id).contentType(type).body(content)
				.retrieve().toEntity(StyleResponse.class);
	}

	private ResponseEntity<byte[]> photo(UUID styleId, UUID imageId) {
		return visitor.get().uri("/{id}/images/{imageId}", styleId, imageId).retrieve().toEntity(byte[].class);
	}

	private StyleResponse read(UUID id) {
		return visitor.get().uri("/{id}", id).retrieve().body(StyleResponse.class);
	}

	private StyleResponse create() {
		String sku = "TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
		return client.post().contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("name", "Shirt " + sku, "price", 10,
						"sizes", List.of(Map.of("sku", sku, "size", "M", "stock", 1))))
				.retrieve().body(StyleResponse.class);
	}

}
