package com.mogada.pos.auth.repository;

import com.mogada.pos.auth.model.LoginSession;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface SessionRepository extends JpaRepository<LoginSession, UUID> {
  Optional<LoginSession> findByTokenHashAndExpiresAtAfter(String tokenHash, Instant now);

  void deleteByTokenHash(String tokenHash);

  void deleteByUserId(UUID userId);

  void deleteByExpiresAtBefore(Instant now);
}
