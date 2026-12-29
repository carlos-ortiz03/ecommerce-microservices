package com.carlosortiz.ecommerce.auth.resource;

import com.carlosortiz.ecommerce.auth.model.SignUpRequest;
import com.carlosortiz.ecommerce.auth.model.UserResponse;
import com.carlosortiz.ecommerce.auth.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/users", produces = MediaType.APPLICATION_JSON_VALUE)
public class UserResource {

	private final UserService service;

	public UserResource(UserService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public UserResponse signUp(@Valid @RequestBody SignUpRequest request) {
		return service.signUp(request);
	}

}
