package com.carlosortiz.ecommerce.gateway;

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
import java.util.function.Consumer;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;

final class TestTokens {

	private static final RSAKey KEY = newKey();

	private TestTokens() {
	}

	static void publishKeys(WireMockExtension auth) {
		auth.stubFor(get("/oauth2/jwks").willReturn(okJson(new JWKSet(KEY).toString())));
	}

	static String valid(String subject) {
		return signed(KEY, claims -> claims.subject(subject));
	}

	static String with(Consumer<JWTClaimsSet.Builder> changes) {
		return signed(KEY, changes);
	}

	static String signedByAnotherKey() {
		return signed(newKey(), claims -> { });
	}

	private static String signed(RSAKey key, Consumer<JWTClaimsSet.Builder> changes) {
		Instant now = Instant.now();
		JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder().subject("someone")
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
