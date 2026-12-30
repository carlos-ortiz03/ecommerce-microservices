package com.carlosortiz.ecommerce.order;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;

public final class TestTokens {

	private static final RSAKey KEY = newKey();

	private TestTokens() {
	}

	public static void publishKeys(WireMockExtension auth) {
		auth.stubFor(get("/oauth2/jwks").willReturn(okJson(new JWKSet(KEY).toString())));
	}

	public static String of(UUID customer) {
		return signed(KEY, claims -> claims.subject(customer.toString()));
	}

	public static String ofAdmin() {
		return with(claims -> claims.claim("roles", List.of("ADMIN")));
	}

	public static String with(Consumer<JWTClaimsSet.Builder> changes) {
		return signed(KEY, changes);
	}

	public static String signedByAnotherKey() {
		return signed(newKey(), claims -> { });
	}

	private static String signed(RSAKey key, Consumer<JWTClaimsSet.Builder> changes) {
		Instant now = Instant.now();
		JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder().subject(UUID.randomUUID().toString())
				.issuer("http://localhost:8080").audience("ecommerce-api")
				.issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(300)));
		changes.accept(claims);
		try {
			SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(),
					claims.build());
			jwt.sign(new RSASSASigner(key));
			return jwt.serialize();
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static RSAKey newKey() {
		try {
			return new RSAKeyGenerator(2048).keyID("test").generate();
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
