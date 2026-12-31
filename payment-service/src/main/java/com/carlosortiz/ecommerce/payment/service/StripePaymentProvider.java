package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.payment.exception.PaymentProviderException;
import com.carlosortiz.ecommerce.payment.model.ChargeResult;
import com.carlosortiz.ecommerce.payment.model.Payment;
import com.stripe.StripeClient;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "stripe")
@EnableConfigurationProperties(StripeProperties.class)
public class StripePaymentProvider implements PaymentProvider {

	private static final Logger log = LoggerFactory.getLogger(StripePaymentProvider.class);

	private final StripeClient stripe;

	private final String shopUrl;

	private final Duration timeToPay;

	// Keep the timeouts together below the gateway's read-timeout: a webhook waits for one call to Stripe
	public StripePaymentProvider(StripeProperties properties, @Value("${payment.time-to-pay}") Duration timeToPay) {
		this.stripe = StripeClient.builder().setApiKey(properties.secretKey()).setApiBase(properties.apiBase())
				.setConnectTimeout(2_000).setReadTimeout(6_000).setMaxNetworkRetries(0).build();
		this.shopUrl = properties.shopUrl();
		this.timeToPay = timeToPay;
	}

	// Build the request only from saved values: Stripe refuses an idempotency key that comes back with other content
	@Override
	public ChargeResult charge(Payment payment) {
		SessionCreateParams request = SessionCreateParams.builder()
				.setMode(SessionCreateParams.Mode.PAYMENT)
				.setUiMode(SessionCreateParams.UiMode.ELEMENTS)
				.addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
				// Keep both off: Stripe would otherwise offer other currencies, and bank or Klarna payments through Link
				.setAdaptivePricing(SessionCreateParams.AdaptivePricing.builder().setEnabled(false).build())
				.setWalletOptions(SessionCreateParams.WalletOptions.builder()
						.setLink(SessionCreateParams.WalletOptions.Link.builder()
								.setDisplay(SessionCreateParams.WalletOptions.Link.Display.NEVER).build())
						.build())
				.setClientReferenceId(payment.getOrderId().toString())
				.setExpiresAt(payment.getCreatedAt().plus(timeToPay).getEpochSecond())
				.setReturnUrl(shopUrl + "/orders/" + payment.getOrderId() + "?paid=1")
				.addLineItem(SessionCreateParams.LineItem.builder()
						.setQuantity(1L)
						.setPriceData(SessionCreateParams.LineItem.PriceData.builder()
								.setCurrency("usd")
								.setUnitAmount(payment.getAmount().movePointRight(2).longValueExact())
								.setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
										.setName("Shirt Shop order").build())
								.build())
						.build())
				.build();
		try {
			Session session = stripe.v1().checkout().sessions().create(request, idempotencyKey("pay-", payment));
			return new ChargeResult.WaitingForCustomer(session.getId(), session.getClientSecret());
		}
		catch (InvalidRequestException ex) {
			log.error("Stripe refused the payment for order {}", payment.getOrderId(), ex);
			return new ChargeResult.Declined("The payment could not be started");
		}
		catch (StripeException ex) {
			throw new PaymentProviderException(ex);
		}
	}

	// Without a saved checkout ID the customer never got the payment form, so nothing can have been paid
	@Override
	public ChargeResult check(Payment payment) {
		if (payment.getCheckoutId() == null) {
			return new ChargeResult.Declined("The payment could not be started");
		}
		try {
			Session session = stripe.v1().checkout().sessions().retrieve(payment.getCheckoutId());
			if (isPaid(session)) {
				return new ChargeResult.Approved();
			}
			return session.getStatus().equals("expired") ? new ChargeResult.Declined("The time to pay ran out")
					: new ChargeResult.WaitingForCustomer(session.getId(), session.getClientSecret());
		}
		catch (StripeException ex) {
			throw new PaymentProviderException(ex);
		}
	}

	@Override
	public boolean refund(Payment payment) {
		if (payment.getCheckoutId() == null) {
			return false;
		}
		try {
			Session session = stripe.v1().checkout().sessions().retrieve(payment.getCheckoutId());
			if (session.getStatus().equals("open")) {
				// Let a refusal fail the call: the customer paid just now, and the next try refunds it
				stripe.v1().checkout().sessions().expire(session.getId());
				return false;
			}
			if (!isPaid(session)) {
				return false;
			}
			stripe.v1().refunds().create(
					RefundCreateParams.builder().setPaymentIntent(session.getPaymentIntent()).build(),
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

	private static boolean isPaid(Session session) {
		return "paid".equals(session.getPaymentStatus());
	}

	private static RequestOptions idempotencyKey(String action, Payment payment) {
		return RequestOptions.builder().setIdempotencyKey(action + payment.getOrderId()).build();
	}

}
