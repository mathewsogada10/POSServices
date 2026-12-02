package com.mogada.pos.sales.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "payment")
public class Payment extends BaseEntity {
  public enum Method {
    CASH,
    CARD,
    MOBILE_MONEY
  }

  @ManyToOne private Sale sale;
  @ManyToOne private SaleReturn saleReturn;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private Method method;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal amount;

  @Column(length = 100)
  private String externalReference;

  @Column(nullable = false, length = 30)
  private String status;

  @Column(length = 50)
  private String reconciledBy;

  private Instant reconciledAt;

  @Column(nullable = false, length = 500)
  private String reconciliationNote = "";
}
