package com.carlosortiz.ecommerce.order.repository;

import com.carlosortiz.ecommerce.order.model.Order;
import com.carlosortiz.ecommerce.order.model.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

	@EntityGraph(attributePaths = "items")
	Optional<Order> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

	Optional<Order> findByIdAndCustomerId(UUID id, UUID customerId);

	Page<Order> findByCustomerId(UUID customerId, Pageable pageable);

	Page<Order> findByStatus(OrderStatus status, Pageable pageable);

}
