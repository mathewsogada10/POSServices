package com.mogada.pos.till.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "till_session")
public class TillSession extends BaseEntity {
  @ManyToOne(optional = false)
  private Register register;

  @Column(nullable = false)
  private UUID userId;

  @Column(nullable = false, length = 50)
  private String cashier;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal openingCash;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal expectedCash;

  @Column(precision = 19, scale = 2)
  private BigDecimal countedCash;

  @Column(nullable = false, length = 500)
  private String closeReason = "";

  private Instant closedAt;

  @Column(length = 50)
  private String closedBy;
}
