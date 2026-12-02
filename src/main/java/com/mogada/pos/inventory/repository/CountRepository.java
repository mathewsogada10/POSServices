package com.mogada.pos.inventory.repository;

import com.mogada.pos.inventory.model.StockCount;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface CountRepository extends JpaRepository<StockCount, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from StockCount c where c.id=:id")
  Optional<StockCount> lockById(@Param("id") UUID id);

  Page<StockCount> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
