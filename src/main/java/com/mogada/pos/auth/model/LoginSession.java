package com.mogada.pos.auth.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "login_session")
public class LoginSession extends BaseEntity {
  @ManyToOne(optional = false, fetch = FetchType.EAGER)
  private UserAccount user;

  @Column(nullable = false, unique = true, length = 64)
  private String tokenHash;

  @Column(nullable = false)
  private Instant expiresAt;
}
