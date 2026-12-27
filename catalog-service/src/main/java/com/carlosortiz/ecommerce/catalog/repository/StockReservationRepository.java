package com.carlosortiz.ecommerce.catalog.repository;

import com.carlosortiz.ecommerce.catalog.model.StockReservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StockReservationRepository extends JpaRepository<StockReservation, UUID> {
}
