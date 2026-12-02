package com.mogada.pos.till.repository;

import com.mogada.pos.till.model.Register;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface RegisterRepository extends JpaRepository<Register, UUID> {
  List<Register> findAllByOrderByNameAsc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from Register r where r.id=:id")
  Optional<Register> lockById(@Param("id") UUID id);
}
