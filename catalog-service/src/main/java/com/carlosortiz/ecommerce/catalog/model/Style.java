package com.carlosortiz.ecommerce.catalog.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Formula;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "styles")
public class Style {

	@Id
	private UUID id;

	@Column(nullable = false)
	private String name;

	@Column(columnDefinition = "text")
	private String description;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal price;

	@OneToMany(mappedBy = "style", cascade = CascadeType.ALL, orphanRemoval = true)
	@BatchSize(size = 100)
	private List<Product> products = new ArrayList<>();

	// Not a column of styles, so a new photo doesn't make an open edit outdated
	@Formula("(select i.id from style_images i where i.style_id = id)")
	private UUID imageId;

	@Version
	private long version;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Style() {
	}

	public Style(String name, String description, BigDecimal price) {
		this.id = UUID.randomUUID();
		update(name, description, price);
	}

	public void update(String name, String description, BigDecimal price) {
		this.name = name;
		this.description = description;
		this.price = price.setScale(2);
	}

	public Product addSize(String sku, Size size, int stock) {
		Product product = new Product(this, sku, size, stock);
		products.add(product);
		return product;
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

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public BigDecimal getPrice() {
		return price;
	}

	public UUID getImageId() {
		return imageId;
	}

	public List<Product> getProducts() {
		return products.stream().sorted(Comparator.comparing(Product::getSize)).toList();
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
