package com.mogada.pos.sales.model;

import com.mogada.pos.catalog.model.Product;
import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "sale_line")
public class SaleLine extends BaseEntity {
  @ManyToOne(optional = false)
  private Sale sale;

  @ManyToOne(optional = false)
  private Product product;

  @Column(nullable = false, length = 150)
  private String name;

  @Column(nullable = false, length = 50)
  private String sku;

  @Column(nullable = false, length = 20)
  private String unit;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal quantity;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal unitPrice;

  @Column(nullable = false, precision = 5, scale = 2)
  private BigDecimal taxRate;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal discount;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal net;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal tax;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal cost;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal returnedQuantity = BigDecimal.ZERO;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal returnedNet = BigDecimal.ZERO;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal returnedTax = BigDecimal.ZERO;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal returnedCost = BigDecimal.ZERO;
}
