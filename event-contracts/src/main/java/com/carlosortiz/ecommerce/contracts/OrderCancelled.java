package com.carlosortiz.ecommerce.contracts;

import java.util.UUID;

public record OrderCancelled(UUID orderId) implements OrderEvent {
}
