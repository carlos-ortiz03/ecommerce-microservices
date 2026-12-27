package com.carlosortiz.ecommerce.catalog.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProductResponse(
		UUID id,
		String sku,
		String name,
		String description,
		BigDecimal price,
		int stock,
		long version,
		Instant createdAt,
		Instant updatedAt) {

	public static ProductResponse from(Product product) {
		return new ProductResponse(product.getId(), product.getSku(), product.getName(),
				product.getDescription(), product.getPrice(), product.getStock(), product.getVersion(),
				product.getCreatedAt(), product.getUpdatedAt());
	}

}
