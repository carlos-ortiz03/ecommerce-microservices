package com.carlosortiz.ecommerce.catalog.service;

import com.carlosortiz.ecommerce.catalog.exception.ProductNotFoundException;
import com.carlosortiz.ecommerce.catalog.exception.StaleVersionException;
import com.carlosortiz.ecommerce.catalog.exception.StockChangeReusedException;
import com.carlosortiz.ecommerce.catalog.model.Product;
import com.carlosortiz.ecommerce.catalog.model.ProductResponse;
import com.carlosortiz.ecommerce.catalog.model.StockChange;
import com.carlosortiz.ecommerce.catalog.model.UpdateProductRequest;
import com.carlosortiz.ecommerce.catalog.repository.ProductRepository;
import com.carlosortiz.ecommerce.catalog.repository.StockChangeRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ProductService {

	private final ProductRepository repository;

	private final StockChangeRepository changes;

	public ProductService(ProductRepository repository, StockChangeRepository changes) {
		this.repository = repository;
		this.changes = changes;
	}

	public Page<ProductResponse> list(Pageable pageable) {
		return repository.findAll(pageable).map(ProductResponse::from);
	}

	public ProductResponse get(UUID id) {
		return ProductResponse.from(find(id));
	}

	@Transactional
	public ProductResponse update(UUID id, UpdateProductRequest request) {
		Product product = find(id);
		if (product.getVersion() != request.version()) {
			throw new StaleVersionException("Product", id, request.version(), product.getVersion());
		}
		product.setStock(request.stock());
		return ProductResponse.from(repository.saveAndFlush(product));
	}

	// Lock the product before looking for an earlier change, so a repeated request waits for the first one
	@Transactional
	public ProductResponse changeStock(UUID id, int change, UUID changeId, String admin) {
		Product product = repository.findAllForUpdate(List.of(id)).stream().findFirst()
				.orElseThrow(() -> new ProductNotFoundException(id));
		StockChange earlier = changes.findById(changeId).orElse(null);
		if (earlier != null) {
			if (!earlier.matches(id, change)) {
				throw new StockChangeReusedException();
			}
			return ProductResponse.from(product);
		}
		product.changeStock(change);
		changes.save(new StockChange(changeId, id, change, admin));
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
