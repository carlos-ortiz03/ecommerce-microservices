package com.carlosortiz.ecommerce.contracts;

import java.util.UUID;

public record PaymentRequired(UUID orderId, String paymentUrl) implements PaymentEvent {
}
