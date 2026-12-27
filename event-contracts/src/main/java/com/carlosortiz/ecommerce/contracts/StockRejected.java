package com.carlosortiz.ecommerce.contracts;

import java.util.UUID;

public record StockRejected(UUID orderId, String reason) implements StockEvent {
}
