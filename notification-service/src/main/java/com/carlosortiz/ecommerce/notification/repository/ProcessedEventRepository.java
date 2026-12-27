package com.carlosortiz.ecommerce.notification.repository;

import com.carlosortiz.ecommerce.notification.model.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {
}
