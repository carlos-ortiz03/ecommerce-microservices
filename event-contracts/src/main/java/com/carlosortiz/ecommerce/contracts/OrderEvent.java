package com.carlosortiz.ecommerce.contracts;

import java.util.UUID;

public sealed interface OrderEvent permits OrderCreated, OrderCancelled {

	UUID orderId();

}
