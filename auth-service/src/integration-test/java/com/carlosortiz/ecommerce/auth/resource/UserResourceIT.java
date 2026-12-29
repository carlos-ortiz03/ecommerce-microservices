package com.carlosortiz.ecommerce.auth.resource;

import com.carlosortiz.ecommerce.auth.TestcontainersConfiguration;
import com.carlosortiz.ecommerce.auth.model.Role;
import com.carlosortiz.ecommerce.auth.model.User;
import com.carlosortiz.ecommerce.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = "management.tracing.export.otlp.enabled=false")
class UserResourceIT {

	private static final String PASSWORD = "correct horse battery";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private UserRepository repository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@BeforeEach
	void setUp() {
		repository.deleteAll();
	}

	@Test
	void signUpCreatesACustomerAndNeverReturnsThePassword() {
		MvcTestResult result = signUp("ana@example.com", PASSWORD);

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$").asMap()
				.containsOnlyKeys("id", "email", "role", "createdAt")
				.containsEntry("email", "ana@example.com")
				.containsEntry("role", "CUSTOMER");
	}

	@Test
	void onlyAHashOfThePasswordIsStored() {
		signUp("ana@example.com", PASSWORD);
		signUp("ben@example.com", PASSWORD);

		User ana = repository.findByEmail("ana@example.com").orElseThrow();
		User ben = repository.findByEmail("ben@example.com").orElseThrow();
		assertThat(ana.getPasswordHash()).startsWith("{bcrypt}").doesNotContain(PASSWORD)
				.isNotEqualTo(ben.getPasswordHash());
		assertThat(passwordEncoder.matches(PASSWORD, ana.getPasswordHash())).isTrue();
		assertThat(passwordEncoder.matches("wrong password", ana.getPasswordHash())).isFalse();
	}

	@Test
	void aClientCannotMakeItselfAnAdmin() {
		MvcTestResult result = post("""
				{"email": "eve@example.com", "password": "%s", "role": "ADMIN"}""".formatted(PASSWORD));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(repository.findByEmail("eve@example.com").orElseThrow().getRole()).isEqualTo(Role.CUSTOMER);
	}

	@Test
	void theSameEmailInAnotherCaseIsAConflict() {
		signUp("ana@example.com", PASSWORD);

		MvcTestResult result = signUp(" Ana@Example.COM ", PASSWORD);

		assertThat(result).hasStatus(HttpStatus.CONFLICT).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(repository.count()).isEqualTo(1);
	}

	@Test
	void simultaneousSignUpsCreateOneAccount() throws Exception {
		Callable<Integer> attempt = () -> signUp("race@example.com", PASSWORD).getResponse().getStatus();

		try (ExecutorService threads = Executors.newFixedThreadPool(4)) {
			List<Integer> statuses = threads.invokeAll(List.of(attempt, attempt, attempt, attempt)).stream()
					.map(future -> future.resultNow()).toList();

			assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409, 409);
		}
		assertThat(repository.count()).isEqualTo(1);
	}

	@Test
	void invalidInputIsRejectedPerField() {
		MvcTestResult result = signUp("not-an-email", "short");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors").asMap().containsOnlyKeys("email", "password");
		assertThat(post("{}")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(post("not json")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void aPasswordTooLongForBcryptIsRejectedNotCutShort() {
		assertThat(signUp("long@example.com", "x".repeat(73))).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(signUp("long@example.com", "é".repeat(37))).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(signUp("long@example.com", "é".repeat(36))).hasStatus(HttpStatus.CREATED);
	}

	private MvcTestResult signUp(String email, String password) {
		return post("""
				{"email": "%s", "password": "%s"}""".formatted(email, password));
	}

	private MvcTestResult post(String json) {
		return mvc.post().uri("/api/users").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
	}

}
