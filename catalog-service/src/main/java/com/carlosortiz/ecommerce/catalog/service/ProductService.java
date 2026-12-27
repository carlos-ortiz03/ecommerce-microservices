package com.carlosortiz.ecommerce.catalog.service;

import com.carlosortiz.ecommerce.catalog.exception.DuplicateSkuException;
import com.carlosortiz.ecommerce.catalog.exception.ProductNotFoundException;
import com.carlosortiz.ecommerce.catalog.exception.StaleProductVersionException;
import com.carlosortiz.ecommerce.catalog.model.CreateProductRequest;
import com.carlosortiz.ecommerce.catalog.model.Product;
import com.carlosortiz.ecommerce.catalog.model.ProductResponse;
import com.carlosortiz.ecommerce.catalog.model.UpdateProductRequest;
import com.carlosortiz.ecommerce.catalog.repository.ProductRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ProductService {

	private final ProductRepository repository;

	public ProductService(ProductRepository repository) {
		this.repository = repository;
	}

	public Page<ProductResponse> list(Pageable pageable) {
		return repository.findAll(pageable).map(ProductResponse::from);
	}

	public ProductResponse get(UUID id) {
		return ProductResponse.from(find(id));
	}

	@Transactional
	public ProductResponse create(CreateProductRequest request) {
		if (repository.existsBySku(request.sku())) {
			throw new DuplicateSkuException(request.sku());
		}
		Product product = new Product(request.sku(), request.name(), request.description(),
				request.price(), request.stock());
		return ProductResponse.from(repository.saveAndFlush(product));
	}

	@Transactional
	public ProductResponse update(UUID id, UpdateProductRequest request) {
		Product product = find(id);
		if (product.getVersion() != request.version()) {
			throw new StaleProductVersionException(id, request.version(), product.getVersion());
		}
		product.update(request.name(), request.description(), request.price(), request.stock());
		return ProductResponse.from(repository.saveAndFlush(product));
	}

	@Transactional
	public void delete(UUID id) {
		repository.delete(find(id));
	}

	private Product find(UUID id) {
		return repository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
	}

}
