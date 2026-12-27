package com.carlosortiz.ecommerce.notification.service;

import com.carlosortiz.ecommerce.notification.model.Email;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class FakeEmailSender implements EmailSender {

	private static final Logger log = LoggerFactory.getLogger(FakeEmailSender.class);

	@Override
	public void send(Email email) {
		log.info("Email for order {}: {} - {}", email.orderId(), email.subject(), email.body());
	}

}
