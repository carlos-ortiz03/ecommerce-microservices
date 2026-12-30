package com.carlosortiz.ecommerce.order.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.util.UUID;

@Embeddable
public record OrderItem(
		@Column(name = "product_id", nullable = false) UUID productId,
		@Column(nullable = false, length = 64) String sku,
		@Column(name = "product_name", nullable = false) String productName,
		@Column(length = 10) String size,
		@Column(name = "unit_price", nullable = false, precision = 12, scale = 2) BigDecimal unitPrice,
		@Column(nullable = false) int quantity) {

	public static OrderItem snapshotOf(CatalogProduct product, int quantity) {
		return new OrderItem(product.id(), product.sku(), product.name(), product.size(),
				product.price().setScale(2), quantity);
	}

	public BigDecimal lineTotal() {
		return unitPrice.multiply(BigDecimal.valueOf(quantity));
	}

}
