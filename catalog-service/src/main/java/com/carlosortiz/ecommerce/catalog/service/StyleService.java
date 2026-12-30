package com.carlosortiz.ecommerce.catalog.service;

import com.carlosortiz.ecommerce.catalog.exception.DuplicateSkuException;
import com.carlosortiz.ecommerce.catalog.exception.StaleVersionException;
import com.carlosortiz.ecommerce.catalog.exception.StyleNotFoundException;
import com.carlosortiz.ecommerce.catalog.model.CreateStyleRequest;
import com.carlosortiz.ecommerce.catalog.model.NewSize;
import com.carlosortiz.ecommerce.catalog.model.Style;
import com.carlosortiz.ecommerce.catalog.model.StyleResponse;
import com.carlosortiz.ecommerce.catalog.model.UpdateStyleRequest;
import com.carlosortiz.ecommerce.catalog.repository.ProductRepository;
import com.carlosortiz.ecommerce.catalog.repository.StyleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class StyleService {

	private final StyleRepository styles;

	private final ProductRepository products;

	public StyleService(StyleRepository styles, ProductRepository products) {
		this.styles = styles;
		this.products = products;
	}

	public Page<StyleResponse> list(Pageable pageable) {
		return styles.findAll(pageable).map(StyleResponse::from);
	}

	public StyleResponse get(UUID id) {
		return StyleResponse.from(find(id));
	}

	@Transactional
	public StyleResponse create(CreateStyleRequest request) {
		Style style = new Style(request.name(), request.description(), request.price());
		request.sizes().forEach(size -> addTo(style, size));
		return StyleResponse.from(styles.saveAndFlush(style));
	}

	@Transactional
	public StyleResponse addSize(UUID id, NewSize size) {
		Style style = find(id);
		addTo(style, size);
		return StyleResponse.from(styles.saveAndFlush(style));
	}

	@Transactional
	public StyleResponse update(UUID id, UpdateStyleRequest request) {
		Style style = find(id);
		if (style.getVersion() != request.version()) {
			throw new StaleVersionException("Style", id, request.version(), style.getVersion());
		}
		style.update(request.name(), request.description(), request.price());
		return StyleResponse.from(styles.saveAndFlush(style));
	}

	@Transactional
	public void delete(UUID id) {
		styles.delete(find(id));
	}

	private void addTo(Style style, NewSize size) {
		if (products.existsBySku(size.sku())) {
			throw new DuplicateSkuException(size.sku());
		}
		style.addSize(size.sku(), size.size(), size.stock());
	}

	private Style find(UUID id) {
		return styles.findById(id).orElseThrow(() -> new StyleNotFoundException(id));
	}

}
