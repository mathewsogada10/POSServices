package com.mogada.pos.sales.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "return_line")
public class ReturnLine extends BaseEntity {
  @ManyToOne(optional = false)
  private SaleReturn saleReturn;

  @ManyToOne(optional = false)
  private SaleLine originalLine;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal quantity;

  @Column(nullable = false)
  private boolean restock;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal net;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal tax;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal cost;
}
