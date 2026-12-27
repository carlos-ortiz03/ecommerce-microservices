package com.carlosortiz.ecommerce.order.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CreateOrderRequest(
		@NotEmpty @Size(max = 20) List<@NotNull @Valid Item> items) {

	public static final int MAX_QUANTITY = 100;

	public record Item(
			@NotNull UUID productId,
			@NotNull @Positive @Max(MAX_QUANTITY) Integer quantity) {
	}

}
