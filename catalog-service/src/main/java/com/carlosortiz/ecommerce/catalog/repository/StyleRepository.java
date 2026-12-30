package com.carlosortiz.ecommerce.catalog.repository;

import com.carlosortiz.ecommerce.catalog.model.Style;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StyleRepository extends JpaRepository<Style, UUID> {
}
