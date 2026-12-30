package com.carlosortiz.ecommerce.auth.service;

import com.carlosortiz.ecommerce.auth.exception.EmailTakenException;
import com.carlosortiz.ecommerce.auth.model.Role;
import com.carlosortiz.ecommerce.auth.model.SignUpRequest;
import com.carlosortiz.ecommerce.auth.model.User;
import com.carlosortiz.ecommerce.auth.model.UserResponse;
import com.carlosortiz.ecommerce.auth.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserService {

	private final UserRepository repository;

	private final PasswordEncoder passwordEncoder;

	public UserService(UserRepository repository, PasswordEncoder passwordEncoder) {
		this.repository = repository;
		this.passwordEncoder = passwordEncoder;
	}

	// Never hash inside a transaction: hashing is slow on purpose and would hold a database connection
	public UserResponse signUp(SignUpRequest request) {
		if (repository.existsByEmail(request.email())) {
			throw new EmailTakenException();
		}
		String hash = passwordEncoder.encode(request.password());
		User user = new User(request.email(), hash, Role.CUSTOMER);
		return UserResponse.from(repository.saveAndFlush(user));
	}

	// Never join a Google login to an existing account by email: whoever signed up may not own that address
	public User findOrCreateGoogleUser(String googleId, String email) {
		return repository.findByGoogleId(googleId).orElseGet(() -> {
			if (repository.existsByEmail(User.normalizeEmail(email))) {
				throw new EmailTakenException();
			}
			return repository.saveAndFlush(User.fromGoogle(googleId, email));
		});
	}

}
