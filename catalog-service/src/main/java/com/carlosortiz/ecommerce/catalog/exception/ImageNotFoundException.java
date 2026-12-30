package com.carlosortiz.ecommerce.catalog.exception;

import java.util.UUID;

public class ImageNotFoundException extends RuntimeException {

	public ImageNotFoundException(UUID id) {
		super("Image " + id + " not found");
	}

}
