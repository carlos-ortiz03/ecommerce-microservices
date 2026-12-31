package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.payment.model.ChargeResult;
import com.carlosortiz.ecommerce.payment.model.Payment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "fake")
public class FakePaymentProvider implements PaymentProvider {

	private static final Logger log = LoggerFactory.getLogger(FakePaymentProvider.class);

	private final BigDecimal declineAbove;

	public FakePaymentProvider(@Value("${payment.fake-provider.decline-above}") BigDecimal declineAbove) {
		this.declineAbove = declineAbove;
	}

	@Override
	public ChargeResult charge(Payment payment) {
		if (payment.getAmount().compareTo(declineAbove) > 0) {
			log.info("Declined {} for order {}", payment.getAmount(), payment.getOrderId());
			return new ChargeResult.Declined("Card declined");
		}
		log.info("Charged {} for order {}", payment.getAmount(), payment.getOrderId());
		return new ChargeResult.Approved();
	}

	@Override
	public ChargeResult check(Payment payment) {
		return payment.getProviderPaymentId() == null ? charge(payment)
				: new ChargeResult.Declined("The payment was started with another provider");
	}

	@Override
	public boolean refund(Payment payment) {
		log.info("Refunded {} for order {}", payment.getAmount(), payment.getOrderId());
		return true;
	}

}
