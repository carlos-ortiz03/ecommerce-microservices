package com.carlosortiz.ecommerce.catalog.model;

import com.carlosortiz.ecommerce.catalog.exception.InvalidStockChangeException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

// One size of a style. Orders, carts and stock reservations point at this, never at the style.
@Entity
@Table(name = "products")
public class Product {

	@Id
	private UUID id;

	@Column(nullable = false, unique = true, length = 64)
	private String sku;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "style_id", nullable = false, updatable = false)
	private Style style;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 10)
	private Size size;

	@Column(nullable = false)
	private int stock;

	@Version
	private long version;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Product() {
	}

	Product(Style style, String sku, Size size, int stock) {
		this.id = UUID.randomUUID();
		this.style = style;
		this.sku = sku;
		this.size = size;
		this.stock = stock;
	}

	public void setStock(int stock) {
		this.stock = stock;
	}

	public void changeStock(int change) {
		long changed = (long) stock + change;
		if (changed < 0 || changed > Integer.MAX_VALUE) {
			throw new InvalidStockChangeException(stock, change);
		}
		stock = (int) changed;
	}

	public boolean hasStock(int quantity) {
		return stock >= quantity;
	}

	public void takeStock(int quantity) {
		if (!hasStock(quantity)) {
			throw new IllegalStateException("Product " + id + " has " + stock + " in stock, not " + quantity);
		}
		stock -= quantity;
	}

	public void returnStock(int quantity) {
		stock += quantity;
	}

	@PrePersist
	void onCreate() {
		createdAt = Instant.now();
		updatedAt = createdAt;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public String getSku() {
		return sku;
	}

	public Style getStyle() {
		return style;
	}

	public Size getSize() {
		return size;
	}

	public int getStock() {
		return stock;
	}

	public long getVersion() {
		return version;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}
