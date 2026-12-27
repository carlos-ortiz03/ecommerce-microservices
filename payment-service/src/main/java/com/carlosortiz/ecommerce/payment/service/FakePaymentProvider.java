package com.carlosortiz.ecommerce.payment.service;

import com.carlosortiz.ecommerce.payment.model.ChargeResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class FakePaymentProvider implements PaymentProvider {

	private static final Logger log = LoggerFactory.getLogger(FakePaymentProvider.class);

	private final BigDecimal declineAbove;

	public FakePaymentProvider(@Value("${payment.fake-provider.decline-above}") BigDecimal declineAbove) {
		this.declineAbove = declineAbove;
	}

	@Override
	public ChargeResult charge(UUID orderId, BigDecimal amount) {
		if (amount.compareTo(declineAbove) > 0) {
			log.info("Declined {} for order {}", amount, orderId);
			return ChargeResult.declined("Card declined");
		}
		log.info("Charged {} for order {}", amount, orderId);
		return ChargeResult.success();
	}

	@Override
	public void refund(UUID orderId, BigDecimal amount) {
		log.info("Refunded {} for order {}", amount, orderId);
	}

}
