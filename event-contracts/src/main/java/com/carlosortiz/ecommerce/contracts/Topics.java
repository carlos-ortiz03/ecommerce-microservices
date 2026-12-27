package com.carlosortiz.ecommerce.contracts;

// Always use the order ID as the record key: Kafka only keeps events in order within one partition
public final class Topics {

	public static final String ORDERS = "orders";

	public static final String STOCK = "stock";

	public static final String PAYMENTS = "payments";

	// Keep the same partition count on every topic, so one consumer instance gets all events of an order
	public static final int PARTITIONS = 3;

	private Topics() {
	}

	// Dead-letter topics belong to one consumer: another service may have handled the same event without a problem
	public static String deadLetter(String topic, String consumerGroup) {
		return topic + "." + consumerGroup + ".dlt";
	}

}
