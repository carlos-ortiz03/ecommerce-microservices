package com.carlosortiz.ecommerce.order.repository;

import com.carlosortiz.ecommerce.order.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {
}
