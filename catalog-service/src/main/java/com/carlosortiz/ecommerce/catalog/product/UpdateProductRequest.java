package com.carlosortiz.ecommerce.catalog.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

// SKU is left out on purpose: it identifies the product to other systems, so it never changes
public record UpdateProductRequest(
		@NotBlank @Size(max = 255) String name,
		String description,
		@NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
		@PositiveOrZero int stock) {
}
