package com.mogada.pos.till.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "cash_movement")
public class CashMovement extends BaseEntity {
  @ManyToOne(optional = false)
  private TillSession session;

  @Column(nullable = false, length = 20)
  private String type;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal amount;

  @Column(nullable = false, length = 500)
  private String reason;

  @Column(nullable = false, length = 50)
  private String actor;
}
