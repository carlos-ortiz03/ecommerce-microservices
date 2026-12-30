package com.carlosortiz.ecommerce.catalog.repository;

import com.carlosortiz.ecommerce.catalog.model.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID> {

	@Override
	@EntityGraph(attributePaths = "style")
	Page<Product> findAll(Pageable pageable);

	boolean existsBySku(String sku);

	// Always lock products in ID order: two orders locking the same products in different orders would deadlock
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Product p where p.id in :ids order by p.id")
	List<Product> findAllForUpdate(Collection<UUID> ids);

}
