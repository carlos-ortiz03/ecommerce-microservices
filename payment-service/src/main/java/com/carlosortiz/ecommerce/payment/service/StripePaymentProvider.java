package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.payment.exception.PaymentProviderException;
import com.carlosortiz.ecommerce.payment.model.ChargeResult;
import com.carlosortiz.ecommerce.payment.model.Payment;
import com.stripe.StripeClient;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.net.RequestOptions;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "stripe")
@EnableConfigurationProperties(StripeProperties.class)
public class StripePaymentProvider implements PaymentProvider {

	private static final Logger log = LoggerFactory.getLogger(StripePaymentProvider.class);

	private final StripeClient stripe;

	private final Duration timeToPay;

	// Keep the timeouts together below the gateway's read-timeout: a webhook waits for one call to Stripe
	public StripePaymentProvider(StripeProperties properties, @Value("${payment.time-to-pay}") Duration timeToPay) {
		this.stripe = StripeClient.builder().setApiKey(properties.secretKey()).setApiBase(properties.apiBase())
				.setConnectTimeout(2_000).setReadTimeout(6_000).setMaxNetworkRetries(0).build();
		this.timeToPay = timeToPay;
	}

	// Build the request only from saved values: Stripe refuses an idempotency key that comes back with other content.
	// Keep the currency and the card-only setting the same as in the frontend's card form, or Stripe refuses to pay
	@Override
	public ChargeResult charge(Payment payment) {
		PaymentIntentCreateParams request = PaymentIntentCreateParams.builder()
				.setAmount(payment.getAmount().movePointRight(2).longValueExact())
				.setCurrency("usd")
				.addAllowedPaymentMethodType(PaymentIntentCreateParams.AllowedPaymentMethodType.CARD)
				.setDescription("Shirt Shop order")
				.putMetadata("order_id", payment.getOrderId().toString())
				.build();
		try {
			PaymentIntent intent = stripe.v1().paymentIntents().create(request, idempotencyKey("pay-", payment));
			return new ChargeResult.WaitingForCustomer(intent.getId(), intent.getClientSecret());
		}
		catch (InvalidRequestException ex) {
			log.error("Stripe refused the payment for order {}", payment.getOrderId(), ex);
			return new ChargeResult.Declined("The payment could not be started");
		}
		catch (StripeException ex) {
			throw new PaymentProviderException(ex);
		}
	}

	// Without a saved ID the customer never got the client secret, so nothing can have been paid
	@Override
	public ChargeResult check(Payment payment) {
		if (payment.getProviderPaymentId() == null) {
			return new ChargeResult.Declined("The payment could not be started");
		}
		try {
			PaymentIntent intent = stripe.v1().paymentIntents().retrieve(payment.getProviderPaymentId());
			if (isPaid(intent)) {
				return new ChargeResult.Approved();
			}
			if (!isCancelled(intent)) {
				if (Instant.now().isBefore(payment.getCreatedAt().plus(timeToPay))) {
					return new ChargeResult.WaitingForCustomer(intent.getId(), intent.getClientSecret());
				}
				// Let a refusal fail the call: the customer paid just now, and the next check accepts it
				stripe.v1().paymentIntents().cancel(intent.getId());
			}
			return new ChargeResult.Declined("The time to pay ran out");
		}
		catch (StripeException ex) {
			throw new PaymentProviderException(ex);
		}
	}

	@Override
	public boolean refund(Payment payment) {
		if (payment.getProviderPaymentId() == null) {
			return false;
		}
		try {
			PaymentIntent intent = stripe.v1().paymentIntents().retrieve(payment.getProviderPaymentId());
			if (isCancelled(intent)) {
				return false;
			}
			if (!isPaid(intent)) {
				// Let a refusal fail the call: the customer paid just now, and the next try refunds it
				stripe.v1().paymentIntents().cancel(intent.getId());
				return false;
			}
			stripe.v1().refunds().create(RefundCreateParams.builder().setPaymentIntent(intent.getId()).build(),
					idempotencyKey("refund-", payment));
			return true;
		}
		catch (StripeException ex) {
			if ("charge_already_refunded".equals(ex.getCode())) {
				return true;
			}
			throw new PaymentProviderException(ex);
		}
	}

	private static boolean isPaid(PaymentIntent intent) {
		return "succeeded".equals(intent.getStatus());
	}

	private static boolean isCancelled(PaymentIntent intent) {
		return "canceled".equals(intent.getStatus());
	}

	private static RequestOptions idempotencyKey(String action, Payment payment) {
		return RequestOptions.builder().setIdempotencyKey(action + payment.getOrderId()).build();
	}

}
