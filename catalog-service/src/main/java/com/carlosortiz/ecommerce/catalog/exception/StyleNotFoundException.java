package com.carlosortiz.ecommerce.catalog.exception;

import java.util.UUID;

public class StyleNotFoundException extends RuntimeException {

	public StyleNotFoundException(UUID id) {
		super("Style " + id + " not found");
	}

}
