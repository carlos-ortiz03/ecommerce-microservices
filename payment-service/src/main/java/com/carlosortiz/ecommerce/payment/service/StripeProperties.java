package com.carlosortiz.ecommerce.payment.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("payment.stripe")
public record StripeProperties(String secretKey, String webhookSecret, String apiBase, String shopUrl) {

	public StripeProperties {
		// Keep this check: the shop must never take real money
		if (secretKey == null || !secretKey.matches("(sk|rk)_test_.+")) {
			throw new IllegalArgumentException("STRIPE_SECRET_KEY must be a Stripe test key (sk_test_... or rk_test_...)");
		}
		if (webhookSecret == null || !webhookSecret.startsWith("whsec_")) {
			throw new IllegalArgumentException("STRIPE_WEBHOOK_SECRET must be a webhook signing secret (whsec_...)");
		}
	}

	@Override
	public String toString() {
		return "StripeProperties[apiBase=" + apiBase + ", shopUrl=" + shopUrl + "]";
	}

}
