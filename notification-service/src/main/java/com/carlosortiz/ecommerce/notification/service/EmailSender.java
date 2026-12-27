package com.carlosortiz.ecommerce.notification.service;

import com.carlosortiz.ecommerce.notification.model.Email;

public interface EmailSender {

	void send(Email email);

}
