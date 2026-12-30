package com.carlosortiz.ecommerce.catalog.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stock_changes")
public class StockChange {

	@Id
	private UUID id;

	@Column(name = "product_id", nullable = false, updatable = false)
	private UUID productId;

	@Column(nullable = false, updatable = false)
	private int change;

	@Column(name = "changed_by", nullable = false, updatable = false)
	private String changedBy;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected StockChange() {
	}

	public StockChange(UUID id, UUID productId, int change, String changedBy) {
		this.id = id;
		this.productId = productId;
		this.change = change;
		this.changedBy = changedBy;
		this.createdAt = Instant.now();
	}

	public boolean matches(UUID productId, int change) {
		return this.productId.equals(productId) && this.change == change;
	}

}
