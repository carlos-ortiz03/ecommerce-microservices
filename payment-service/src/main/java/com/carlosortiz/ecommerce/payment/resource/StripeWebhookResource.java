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
import java.util.Set;

@RestController
@ConditionalOnProperty(name = "payment.provider", havingValue = "stripe")
public class StripeWebhookResource {

	// Skip payment_intent.payment_failed: after a declined card the customer can still try another one
	private static final Set<String> EVENTS = Set.of("payment_intent.succeeded", "payment_intent.canceled");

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
		if (EVENTS.contains(event.path("type").asString(""))) {
			payments.settle(event.path("data").path("object").path("id").asString(""));
		}
	}

}
