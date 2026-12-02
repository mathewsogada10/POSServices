package com.mogada.pos.purchasing.model;

import com.mogada.pos.catalog.model.Product;
import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "purchase_line")
public class PurchaseLine extends BaseEntity {
  @ManyToOne(optional = false)
  private PurchaseOrder order;

  @ManyToOne(optional = false)
  private Product product;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal quantity;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal received = BigDecimal.ZERO;

  @Column(nullable = false, precision = 19, scale = 6)
  private BigDecimal unitCost;
}
