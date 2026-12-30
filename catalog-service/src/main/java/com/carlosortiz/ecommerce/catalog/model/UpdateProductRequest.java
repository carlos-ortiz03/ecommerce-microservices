package com.carlosortiz.ecommerce.catalog.model;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateProductRequest(@NotNull @PositiveOrZero Integer stock, @NotNull Long version) {
}
