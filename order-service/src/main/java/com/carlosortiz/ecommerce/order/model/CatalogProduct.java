package com.carlosortiz.ecommerce.order.model;

import java.math.BigDecimal;
import java.util.UUID;

// Each service declares its own view of another service's data; never share response classes between services
public record CatalogProduct(UUID id, String sku, String name, String size, BigDecimal price) {
}
