package com.carlosortiz.ecommerce.catalog.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProductResponse(
		UUID id,
		UUID styleId,
		String sku,
		Size size,
		String name,
		String description,
		BigDecimal price,
		int stock,
		long version,
		Instant createdAt,
		Instant updatedAt) {

	public static ProductResponse from(Product product) {
		Style style = product.getStyle();
		return new ProductResponse(product.getId(), style.getId(), product.getSku(), product.getSize(),
				style.getName(), style.getDescription(), style.getPrice(), product.getStock(), product.getVersion(),
				product.getCreatedAt(), product.getUpdatedAt());
	}

}
