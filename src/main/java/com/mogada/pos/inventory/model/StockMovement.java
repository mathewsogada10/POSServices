package com.mogada.pos.inventory.model;

import com.mogada.pos.catalog.model.Product;
import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "stock_movement")
public class StockMovement extends BaseEntity {
  @ManyToOne(optional = false)
  private Product product;

  @Column(nullable = false, length = 30)
  private String type;

  @Column(nullable = false, length = 100)
  private String reference;

  @Column(nullable = false, length = 500)
  private String notes;

  @Column(nullable = false, length = 50)
  private String actor;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal quantity;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal valueChange;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal lossValue;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal balanceAfter;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal valueAfter;
}
