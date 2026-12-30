package com.carlosortiz.ecommerce.auth.service;

import com.carlosortiz.ecommerce.auth.model.User;
import com.carlosortiz.ecommerce.auth.repository.UserRepository;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

import java.util.Collections;
import java.util.UUID;

@Configuration(proxyBeanMethods = false)
public class TokenConfig {

	// Must match the audience the gateway requires; ID tokens don't have it, so they can't be used on the API
	static final String API_AUDIENCE = "ecommerce-api";

	@Bean
	JWKSource<SecurityContext> signingKeys(SigningKeyStore store) {
		return new ImmutableJWKSet<>(new JWKSet(store.loadOrCreate()));
	}

	@Bean
	OAuth2AuthorizationService authorizationService(JdbcOperations jdbc, RegisteredClientRepository clients) {
		return new JdbcOAuth2AuthorizationService(jdbc, clients);
	}

	// Always read the user again: a refreshed token must carry the current role
	@Bean
	OAuth2TokenCustomizer<JwtEncodingContext> tokenClaims(UserRepository users) {
		return context -> {
			User user = users.findById(UUID.fromString(context.getPrincipal().getName()))
					.orElseThrow(() -> new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT));
			if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
				// Never use List.of in claims: stored logins can't be read back with it, which breaks refresh
				context.getClaims().audience(Collections.singletonList(API_AUDIENCE))
						.claim("roles", Collections.singletonList(user.getRole().name()));
			}
			else if (OidcParameterNames.ID_TOKEN.equals(context.getTokenType().getValue())) {
				context.getClaims().claim("email", user.getEmail())
						.claim("roles", Collections.singletonList(user.getRole().name()));
			}
		};
	}

}
