package com.carlosortiz.ecommerce.contracts;

import java.util.UUID;

public sealed interface PaymentEvent permits PaymentRequired, PaymentSucceeded, PaymentFailed {

	UUID orderId();

}
