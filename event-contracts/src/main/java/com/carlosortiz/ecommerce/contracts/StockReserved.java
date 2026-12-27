package com.carlosortiz.ecommerce.contracts;

import java.math.BigDecimal;
import java.util.UUID;

public record StockReserved(UUID orderId, BigDecimal total) implements StockEvent {
}
