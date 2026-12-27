package com.carlosortiz.ecommerce.contracts;

import java.util.UUID;

public record PaymentFailed(UUID orderId, String reason) implements PaymentEvent {
}
