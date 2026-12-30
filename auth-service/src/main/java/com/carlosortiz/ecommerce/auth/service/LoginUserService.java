package com.carlosortiz.ecommerce.auth.service;

import com.carlosortiz.ecommerce.auth.model.User;
import com.carlosortiz.ecommerce.auth.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class LoginUserService implements UserDetailsService {

	private final UserRepository repository;

	public LoginUserService(UserRepository repository) {
		this.repository = repository;
	}

	// The username must stay the user's ID: it becomes the token's subject, and an email can change
	@Override
	public UserDetails loadUserByUsername(String email) {
		User user = repository.findByEmail(User.normalizeEmail(email))
				.filter(User::hasPassword)
				.orElseThrow(() -> new UsernameNotFoundException("No such user"));
		return org.springframework.security.core.userdetails.User.withUsername(user.getId().toString())
				.password(user.getPasswordHash())
				.roles(user.getRole().name())
				.build();
	}

}
