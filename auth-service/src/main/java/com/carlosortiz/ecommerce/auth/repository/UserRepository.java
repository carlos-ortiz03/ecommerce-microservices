package com.carlosortiz.ecommerce.auth.repository;

import com.carlosortiz.ecommerce.auth.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

	boolean existsByEmail(String email);

	Optional<User> findByEmail(String email);

	Optional<User> findByGoogleId(String googleId);

}
