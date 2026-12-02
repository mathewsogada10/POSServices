package com.mogada.pos.catalog.repository;

import com.mogada.pos.catalog.model.Product;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, UUID> {
  @Query(
      "select p from Product p where (:inactive = true or p.active = true) and (:low = false or p.quantity <= p.reorderLevel) and (p.id = :id or lower(p.name) like :pattern escape '!' or lower(p.sku) like :pattern escape '!' or :exact member of p.barcodes)")
  Page<Product> search(
      @Param("pattern") String pattern,
      @Param("exact") String exact,
      @Param("id") UUID id,
      @Param("inactive") boolean inactive,
      @Param("low") boolean low,
      Pageable pageable);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Product p where p.id = :id")
  Optional<Product> lockById(@Param("id") UUID id);

  Optional<Product> findBySku(String sku);

  @Query(
      "select p from Product p where p.active = true and (p.id = :id or lower(p.sku) = lower(:code) or :code member of p.barcodes)")
  List<Product> lookup(@Param("code") String code, @Param("id") UUID id, Pageable pageable);
}
