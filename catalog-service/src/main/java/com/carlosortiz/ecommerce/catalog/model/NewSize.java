package com.carlosortiz.ecommerce.catalog.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

public record NewSize(
		@NotBlank @jakarta.validation.constraints.Size(max = 64) @Pattern(regexp = "[A-Z0-9]+(-[A-Z0-9]+)*",
				message = "must be uppercase letters and digits, separated by single dashes") String sku,
		@NotNull Size size,
		@NotNull @PositiveOrZero Integer stock) {
}
