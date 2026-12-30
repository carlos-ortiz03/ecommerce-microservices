package com.carlosortiz.ecommerce.catalog.repository;

import com.carlosortiz.ecommerce.catalog.model.StockChange;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StockChangeRepository extends JpaRepository<StockChange, UUID> {
}
