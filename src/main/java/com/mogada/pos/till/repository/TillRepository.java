package com.mogada.pos.till.repository;

import com.mogada.pos.till.model.TillSession;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TillRepository extends JpaRepository<TillSession, UUID> {
  Optional<TillSession> findByUserIdAndClosedAtIsNull(UUID userId);

  boolean existsByRegisterIdAndClosedAtIsNull(UUID registerId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from TillSession s where s.id=:id")
  Optional<TillSession> lockById(@Param("id") UUID id);

  Page<TillSession> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
