package com.carlosortiz.ecommerce.auth.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("google-login")
public record GoogleLoginProperties(String clientId, String clientSecret, String redirectUri, String issuer,
		String authorizationUri, String tokenUri, String jwkSetUri) {

	public boolean enabled() {
		return !clientId.isBlank();
	}

}
