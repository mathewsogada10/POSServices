package com.mogada.pos.sales.repository;

import com.mogada.pos.sales.model.Sale;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SaleRepository extends JpaRepository<Sale, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from Sale s where s.id=:id")
  Optional<Sale> lockById(@Param("id") UUID id);

  @Query(
      "select s from Sale s where (:cashier is null or s.cashier=:cashier) and lower(s.reference) like :pattern escape '!' order by s.createdAt desc")
  Page<Sale> search(
      @Param("cashier") String cashier, @Param("pattern") String pattern, Pageable pageable);
}
