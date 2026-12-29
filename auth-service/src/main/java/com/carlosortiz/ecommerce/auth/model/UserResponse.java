package com.carlosortiz.ecommerce.auth.model;

import java.time.Instant;
import java.util.UUID;

// Never add the password or its hash here
public record UserResponse(UUID id, String email, Role role, Instant createdAt) {

	public static UserResponse from(User user) {
		return new UserResponse(user.getId(), user.getEmail(), user.getRole(), user.getCreatedAt());
	}

}
