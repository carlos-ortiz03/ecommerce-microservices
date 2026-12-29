package com.carlosortiz.ecommerce.auth.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record SignUpRequest(
		@NotBlank @Email @Size(max = 254) String email,
		// Keep the byte limit while passwords use BCrypt: it can't hash more than 72 bytes
		@NotBlank @Size(min = 12, message = "must be at least 12 characters long") @MaxBytes(72) String password) {

	public SignUpRequest {
		email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
	}

	// Never let a password reach a log line
	@Override
	public String toString() {
		return "SignUpRequest[email=" + email + "]";
	}

}
