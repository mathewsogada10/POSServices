package com.mogada.pos.inventory.repository;

import com.mogada.pos.inventory.model.StockMovement;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface MovementRepository extends JpaRepository<StockMovement, UUID> {
  @Query(
      "select m from StockMovement m where (:product is null or m.product.id=:product) order by m.createdAt desc, m.id desc")
  Page<StockMovement> list(@Param("product") UUID product, Pageable page);
}
