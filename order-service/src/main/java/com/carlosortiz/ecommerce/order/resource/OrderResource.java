package com.carlosortiz.ecommerce.order.resource;

import com.carlosortiz.ecommerce.order.model.CreateOrderRequest;
import com.carlosortiz.ecommerce.order.model.OrderResponse;
import com.carlosortiz.ecommerce.order.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.web.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
// Always declare produces: otherwise a bad Accept header fails only after the change is saved
@RequestMapping(path = "/api/orders", produces = MediaType.APPLICATION_JSON_VALUE)
public class OrderResource {

	private final OrderService service;

	public OrderResource(OrderService service) {
		this.service = service;
	}

	@PostMapping
	public ResponseEntity<OrderResponse> create(@AuthenticationPrincipal Jwt token,
			@RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
			@Valid @RequestBody CreateOrderRequest request) {
		OrderResponse created = service.create(customerId(token), idempotencyKey, request);
		// Location headers are always relative, so they stay correct behind the gateway
		return ResponseEntity.created(URI.create("/api/orders/" + created.id())).body(created);
	}

	@GetMapping
	public PagedModel<OrderResponse> list(@AuthenticationPrincipal Jwt token,
			@RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return new PagedModel<>(service.list(customerId(token), page, size));
	}

	@GetMapping("/{id}")
	public OrderResponse get(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		return service.get(customerId(token), id);
	}

	@PostMapping("/{id}/cancel")
	public OrderResponse cancel(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		return service.cancel(customerId(token), id);
	}

	// The customer always comes from the token, never from the request
	private static UUID customerId(Jwt token) {
		return UUID.fromString(token.getSubject());
	}

}
