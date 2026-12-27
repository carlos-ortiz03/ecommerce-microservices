package com.carlosortiz.ecommerce.messaging;

import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;

import java.util.LinkedHashMap;
import java.util.Map;

// Bytes must be sent unchanged: outbox payloads are already JSON, and a dead letter must match the unreadable original
public class EventSerializer extends DelegatingByTypeSerializer {

	public EventSerializer() {
		super(delegates(), true);
	}

	private static Map<Class<?>, Serializer<?>> delegates() {
		Map<Class<?>, Serializer<?>> delegates = new LinkedHashMap<>();
		delegates.put(byte[].class, new ByteArraySerializer());
		delegates.put(Object.class, new JacksonJsonSerializer<>());
		return delegates;
	}

}
