package com.carlosortiz.ecommerce.payment;

import com.carlosortiz.ecommerce.payment.model.ChargeResult;
import com.carlosortiz.ecommerce.payment.service.FakePaymentProvider;
import com.carlosortiz.ecommerce.payment.service.PaymentProvider;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@TestComponent
@Primary
public class RecordingPaymentProvider implements PaymentProvider {

	public record Call(UUID orderId, BigDecimal amount) {
	}

	private final FakePaymentProvider delegate;

	private final List<Call> charges = new CopyOnWriteArrayList<>();

	private final List<Call> refunds = new CopyOnWriteArrayList<>();

	public RecordingPaymentProvider(FakePaymentProvider delegate) {
		this.delegate = delegate;
	}

	@Override
	public ChargeResult charge(UUID orderId, BigDecimal amount) {
		charges.add(new Call(orderId, amount));
		return delegate.charge(orderId, amount);
	}

	@Override
	public void refund(UUID orderId, BigDecimal amount) {
		refunds.add(new Call(orderId, amount));
		delegate.refund(orderId, amount);
	}

	public List<Call> chargesFor(UUID orderId) {
		return charges.stream().filter(call -> call.orderId().equals(orderId)).toList();
	}

	public List<Call> refundsFor(UUID orderId) {
		return refunds.stream().filter(call -> call.orderId().equals(orderId)).toList();
	}

}
