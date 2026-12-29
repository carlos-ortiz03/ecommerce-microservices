package com.carlosortiz.ecommerce.auth.service;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.text.ParseException;
import java.util.Optional;
import java.util.UUID;

@Component
public class SigningKeyStore {

	private final JdbcClient jdbc;

	public SigningKeyStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	// Always read the key back after inserting: another instance may have stored its own first
	public RSAKey loadOrCreate() {
		return load().orElseGet(() -> {
			jdbc.sql("INSERT INTO signing_key (jwk) VALUES (:jwk) ON CONFLICT DO NOTHING")
					.param("jwk", generate().toJSONString()).update();
			return load().orElseThrow();
		});
	}

	private Optional<RSAKey> load() {
		return jdbc.sql("SELECT jwk FROM signing_key").query(String.class).optional().map(SigningKeyStore::parse);
	}

	private static RSAKey generate() {
		try {
			return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString())
					.keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256).generate();
		}
		catch (JOSEException ex) {
			throw new IllegalStateException("Could not generate the signing key", ex);
		}
	}

	// Never chain the parse error: its message could contain the private key
	private static RSAKey parse(String jwk) {
		try {
			return RSAKey.parse(jwk);
		}
		catch (ParseException ex) {
			throw new IllegalStateException("The stored signing key is unreadable");
		}
	}

}
