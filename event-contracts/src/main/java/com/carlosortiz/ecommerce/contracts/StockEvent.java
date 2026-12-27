package com.carlosortiz.ecommerce.contracts;

import java.util.UUID;

public sealed interface StockEvent permits StockReserved, StockRejected {

	UUID orderId();

}
