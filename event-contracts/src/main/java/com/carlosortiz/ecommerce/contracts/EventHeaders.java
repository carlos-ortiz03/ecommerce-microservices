package com.carlosortiz.ecommerce.contracts;

public final class EventHeaders {

	// Every event carries this header, and publishing the same event again must reuse its ID: consumers use it to skip repeats
	public static final String EVENT_ID = "event-id";

	private EventHeaders() {
	}

}
