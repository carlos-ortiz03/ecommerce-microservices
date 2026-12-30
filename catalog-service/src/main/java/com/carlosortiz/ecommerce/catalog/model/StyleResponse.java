package com.carlosortiz.ecommerce.catalog.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record StyleResponse(
		UUID id,
		String name,
		String description,
		BigDecimal price,
		UUID imageId,
		List<SizeInStock> sizes,
		long version,
		Instant createdAt,
		Instant updatedAt) {

	public record SizeInStock(UUID productId, String sku, Size size, int stock, long version) {
	}

	public static StyleResponse from(Style style) {
		List<SizeInStock> sizes = style.getProducts().stream()
				.map(product -> new SizeInStock(product.getId(), product.getSku(), product.getSize(),
						product.getStock(), product.getVersion()))
				.toList();
		return new StyleResponse(style.getId(), style.getName(), style.getDescription(), style.getPrice(),
				style.getImageId(), sizes, style.getVersion(), style.getCreatedAt(), style.getUpdatedAt());
	}

}
