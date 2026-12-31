package com.carlosortiz.ecommerce.payment.repository;

import com.carlosortiz.ecommerce.payment.model.Payment;
import com.carlosortiz.ecommerce.payment.model.PaymentStatus;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

	Optional<Payment> findByProviderPaymentId(String providerPaymentId);

	List<Payment> findByStatusOrderByCreatedAt(PaymentStatus status, Limit limit);

	List<Payment> findByStatusAndCreatedAtBeforeOrderByCreatedAt(PaymentStatus status, Instant before, Limit limit);

}
