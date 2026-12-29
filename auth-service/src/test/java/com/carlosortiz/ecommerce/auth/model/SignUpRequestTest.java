package com.carlosortiz.ecommerce.auth.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SignUpRequestTest {

	@Test
	void emailIsNormalized() {
		assertThat(new SignUpRequest(" Ana@Example.COM ", "secret").email()).isEqualTo("ana@example.com");
	}

	@Test
	void passwordIsNotPrinted() {
		assertThat(new SignUpRequest("ana@example.com", "secret").toString()).doesNotContain("secret");
	}

}
