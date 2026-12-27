package com.carlosortiz.ecommerce.contracts;

import java.util.UUID;

public sealed interface PaymentEvent permits PaymentSucceeded, PaymentFailed {

	UUID orderId();

}
