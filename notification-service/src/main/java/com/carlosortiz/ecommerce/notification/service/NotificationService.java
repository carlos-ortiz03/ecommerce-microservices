package com.carlosortiz.ecommerce.notification.service;

import com.carlosortiz.ecommerce.notification.model.Email;
import com.carlosortiz.ecommerce.notification.model.ProcessedEvent;
import com.carlosortiz.ecommerce.notification.repository.ProcessedEventRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class NotificationService {

	private final ProcessedEventRepository processed;

	private final EmailSender sender;

	public NotificationService(ProcessedEventRepository processed, EmailSender sender) {
		this.processed = processed;
		this.sender = sender;
	}

	// Record the event only after sending: a crash in between repeats an email, the other order would lose it
	public void notifyOnce(UUID eventId, Email email) {
		if (processed.existsById(eventId)) {
			return;
		}
		sender.send(email);
		processed.save(new ProcessedEvent(eventId));
	}

}
