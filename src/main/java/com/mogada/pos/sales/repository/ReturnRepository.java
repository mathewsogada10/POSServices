package com.mogada.pos.sales.repository;

import com.mogada.pos.sales.model.SaleReturn;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReturnRepository extends JpaRepository<SaleReturn, UUID> {
  List<SaleReturn> findBySaleIdOrderByCreatedAtDesc(UUID saleId);
}
