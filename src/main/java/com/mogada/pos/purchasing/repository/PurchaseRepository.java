package com.mogada.pos.purchasing.repository;

import com.mogada.pos.purchasing.model.PurchaseOrder;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface PurchaseRepository extends JpaRepository<PurchaseOrder, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from PurchaseOrder o where o.id=:id")
  Optional<PurchaseOrder> lockById(@Param("id") UUID id);

  Page<PurchaseOrder> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
