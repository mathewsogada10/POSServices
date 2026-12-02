package com.mogada.pos.sales.repository;

import com.mogada.pos.sales.model.Payment;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select p from Payment p where p.id=:id")
  Optional<Payment> lockById(@Param("id") UUID id);

  Page<Payment> findByStatusOrderByCreatedAtDesc(String status, Pageable pageable);

  @Query("select p from Payment p where p.saleReturn.sale.id=:saleId")
  List<Payment> refunded(@Param("saleId") UUID saleId);
}
