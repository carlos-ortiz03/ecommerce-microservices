package com.carlosortiz.ecommerce.catalog.resource;

import com.carlosortiz.ecommerce.catalog.model.CreateStyleRequest;
import com.carlosortiz.ecommerce.catalog.model.NewSize;
import com.carlosortiz.ecommerce.catalog.model.StyleResponse;
import com.carlosortiz.ecommerce.catalog.model.UpdateStyleRequest;
import com.carlosortiz.ecommerce.catalog.service.StyleService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
// Always declare produces: otherwise a bad Accept header fails only after the change is saved
@RequestMapping(path = "/api/styles", produces = MediaType.APPLICATION_JSON_VALUE)
public class StyleResource {

	private final StyleService service;

	public StyleResource(StyleService service) {
		this.service = service;
	}

	@GetMapping
	public PagedModel<StyleResponse> list(@PageableDefault(size = 20, sort = {"name", "id"}) Pageable pageable) {
		return new PagedModel<>(service.list(pageable));
	}

	@GetMapping("/{id}")
	public StyleResponse get(@PathVariable UUID id) {
		return service.get(id);
	}

	@PostMapping
	public ResponseEntity<StyleResponse> create(@Valid @RequestBody CreateStyleRequest request) {
		StyleResponse created = service.create(request);
		// Location headers are always relative, so they stay correct behind the gateway
		return ResponseEntity.created(URI.create("/api/styles/" + created.id())).body(created);
	}

	@PostMapping("/{id}/sizes")
	@ResponseStatus(HttpStatus.CREATED)
	public StyleResponse addSize(@PathVariable UUID id, @Valid @RequestBody NewSize size) {
		return service.addSize(id, size);
	}

	@PutMapping("/{id}")
	public StyleResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateStyleRequest request) {
		return service.update(id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable UUID id) {
		service.delete(id);
	}

}
