package com.carlosortiz.ecommerce.contracts;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentSucceeded(UUID orderId, BigDecimal amount) implements PaymentEvent {
}
