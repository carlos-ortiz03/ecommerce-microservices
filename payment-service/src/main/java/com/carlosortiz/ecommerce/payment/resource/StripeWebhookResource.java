package com.carlosortiz.ecommerce.payment.resource;

import com.carlosortiz.ecommerce.payment.exception.InvalidWebhookException;
import com.carlosortiz.ecommerce.payment.service.PaymentService;
import com.carlosortiz.ecommerce.payment.service.StripeProperties;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.net.Webhook;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

@RestController
@ConditionalOnProperty(name = "payment.provider", havingValue = "stripe")
public class StripeWebhookResource {

	private static final long MAX_AGE_SECONDS = 300;

	private final PaymentService payments;

	private final JsonMapper json;

	private final String secret;

	public StripeWebhookResource(PaymentService payments, JsonMapper json, StripeProperties properties) {
		this.payments = payments;
		this.json = json;
		this.secret = properties.webhookSecret();
	}

	// Check the signature on the bytes as they arrived: parsing and writing the JSON again would change them
	@PostMapping("/api/payments/webhook")
	void receive(@RequestBody byte[] body, @RequestHeader("Stripe-Signature") String signature) {
		String payload = new String(body, StandardCharsets.UTF_8);
		try {
			Webhook.Signature.verifyHeader(payload, signature, secret, MAX_AGE_SECONDS);
		}
		catch (SignatureVerificationException ex) {
			throw new InvalidWebhookException(ex);
		}
		JsonNode event = json.readTree(payload);
		if (event.path("type").asString("").startsWith("checkout.session.")) {
			payments.settle(event.path("data").path("object").path("id").asString(""));
		}
	}

}
