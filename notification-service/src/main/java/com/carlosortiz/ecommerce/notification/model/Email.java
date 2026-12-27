package com.carlosortiz.ecommerce.notification.model;

import java.util.UUID;

public record Email(UUID orderId, String subject, String body) {
}
