package com.carlosortiz.ecommerce.catalog.model;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ChangeStockRequest(@NotNull @Min(-1_000_000) @Max(1_000_000) Integer change) {

	@AssertTrue(message = "must not be 0")
	boolean isChange() {
		return change == null || change != 0;
	}

}
