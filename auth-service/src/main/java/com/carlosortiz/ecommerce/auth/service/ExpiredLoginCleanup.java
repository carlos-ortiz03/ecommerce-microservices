package com.carlosortiz.ecommerce.auth.service;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@EnableScheduling
public class ExpiredLoginCleanup {

	private final JdbcClient jdbc;

	public ExpiredLoginCleanup(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
	public int deleteExpired() {
		return jdbc.sql("""
				DELETE FROM oauth2_authorization
				WHERE coalesce(refresh_token_expires_at, access_token_expires_at, authorization_code_expires_at) < now()
				""").update();
	}

}
