package com.carlosortiz.ecommerce.catalog.model;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateProductRequest(
		// Uppercase letters, digits and dashes only, so "mug-wht" and "MUG-WHT" can't both exist
		@NotBlank @Size(max = 64) @Pattern(regexp = "[A-Z0-9]+(-[A-Z0-9]+)*",
				message = "must be uppercase letters and digits, separated by single dashes") String sku,
		@NotBlank @Size(max = 255) String name,
		@Size(max = 2000) String description,
		@NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
		@NotNull @PositiveOrZero Integer stock) {
}
