package com.mogada.pos.till.repository;

import com.mogada.pos.till.model.CashMovement;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashMovementRepository extends JpaRepository<CashMovement, UUID> {
  List<CashMovement> findBySessionIdOrderByCreatedAtDesc(UUID sessionId);
}
