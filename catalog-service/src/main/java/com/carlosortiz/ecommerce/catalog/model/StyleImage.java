package com.carlosortiz.ecommerce.catalog.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "style_images")
public class StyleImage {

	@Id
	private UUID id;

	@Column(name = "style_id", nullable = false, updatable = false)
	private UUID styleId;

	@Column(name = "content_type", nullable = false, updatable = false, length = 20)
	private String contentType;

	@Column(nullable = false, updatable = false)
	private byte[] content;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected StyleImage() {
	}

	public StyleImage(UUID styleId, String contentType, byte[] content) {
		this.id = UUID.randomUUID();
		this.styleId = styleId;
		this.contentType = contentType;
		this.content = content;
		this.createdAt = Instant.now();
	}

	public String getContentType() {
		return contentType;
	}

	public byte[] getContent() {
		return content;
	}

}
