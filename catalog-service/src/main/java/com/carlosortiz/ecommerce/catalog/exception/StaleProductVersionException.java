package com.carlosortiz.ecommerce.catalog.exception;

import java.util.UUID;

public class StaleProductVersionException extends RuntimeException {

	public StaleProductVersionException(UUID id, long sentVersion, long currentVersion) {
		super("Product " + id + " is at version " + currentVersion + " but the request was based on version "
				+ sentVersion + "; reload and retry");
	}

}
