package com.carlosortiz.ecommerce.notification.service;

import com.carlosortiz.ecommerce.notification.model.Email;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@TestComponent
@Primary
public class RecordingEmailSender implements EmailSender {

	private final List<Email> sent = new CopyOnWriteArrayList<>();

	private final Map<UUID, Integer> failuresLeft = new ConcurrentHashMap<>();

	private final Map<UUID, RuntimeException> failures = new ConcurrentHashMap<>();

	@Override
	public void send(Email email) {
		int left = failuresLeft.getOrDefault(email.orderId(), 0);
		if (left > 0) {
			failuresLeft.put(email.orderId(), left - 1);
			throw failures.get(email.orderId());
		}
		sent.add(email);
	}

	public void failNext(UUID orderId, int times, RuntimeException failure) {
		failures.put(orderId, failure);
		failuresLeft.put(orderId, times);
	}

	public List<String> subjectsFor(UUID orderId) {
		return sent.stream().filter(email -> email.orderId().equals(orderId)).map(Email::subject).toList();
	}

}
