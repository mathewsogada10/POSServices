package com.mogada.pos.purchasing.repository;

import com.mogada.pos.purchasing.model.Supplier;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupplierRepository extends JpaRepository<Supplier, UUID> {
  @Query(
      "select s from Supplier s where lower(s.name) like :pattern escape '!' or lower(s.contact) like :pattern escape '!'")
  Page<Supplier> search(@Param("pattern") String pattern, Pageable pageable);
}
