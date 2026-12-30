package com.carlosortiz.ecommerce.catalog.repository;

import com.carlosortiz.ecommerce.catalog.model.StyleImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface StyleImageRepository extends JpaRepository<StyleImage, UUID> {

	Optional<StyleImage> findByIdAndStyleId(UUID id, UUID styleId);

	@Modifying
	@Query("delete from StyleImage i where i.styleId = :styleId")
	void deleteByStyleId(UUID styleId);

}
