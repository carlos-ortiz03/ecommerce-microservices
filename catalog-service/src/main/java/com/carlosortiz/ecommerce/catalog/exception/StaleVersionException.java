package com.carlosortiz.ecommerce.catalog.exception;

import java.util.UUID;

public class StaleVersionException extends RuntimeException {

	public StaleVersionException(String what, UUID id, long sentVersion, long currentVersion) {
		super(what + " " + id + " is at version " + currentVersion + " but the request was based on version "
				+ sentVersion + "; reload and retry");
	}

}
