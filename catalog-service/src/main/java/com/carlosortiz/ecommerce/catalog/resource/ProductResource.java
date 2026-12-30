package com.carlosortiz.ecommerce.catalog.resource;

import com.carlosortiz.ecommerce.catalog.model.ChangeStockRequest;
import com.carlosortiz.ecommerce.catalog.model.ProductResponse;
import com.carlosortiz.ecommerce.catalog.model.UpdateProductRequest;
import com.carlosortiz.ecommerce.catalog.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
// Always declare produces: otherwise a bad Accept header fails only after the change is saved
@RequestMapping(path = "/api/products", produces = MediaType.APPLICATION_JSON_VALUE)
public class ProductResource {

	private final ProductService service;

	public ProductResource(ProductService service) {
		this.service = service;
	}

	@GetMapping
	public PagedModel<ProductResponse> list(@PageableDefault(size = 20, sort = {"style.name", "sku"}) Pageable pageable) {
		return new PagedModel<>(service.list(pageable));
	}

	@GetMapping("/{id}")
	public ProductResponse get(@PathVariable UUID id) {
		return service.get(id);
	}

	@PutMapping("/{id}")
	public ProductResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateProductRequest request) {
		return service.update(id, request);
	}

	@PostMapping("/{id}/stock-changes")
	public ProductResponse changeStock(@PathVariable UUID id, @RequestHeader("Idempotency-Key") UUID changeId,
			@Valid @RequestBody ChangeStockRequest request, @AuthenticationPrincipal Jwt token) {
		return service.changeStock(id, request.change(), changeId, token.getSubject());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable UUID id) {
		service.delete(id);
	}

}
