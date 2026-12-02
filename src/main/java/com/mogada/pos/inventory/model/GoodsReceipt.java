package com.mogada.pos.inventory.model;

import com.mogada.pos.common.model.BaseEntity;
import com.mogada.pos.purchasing.model.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "goods_receipt")
public class GoodsReceipt extends BaseEntity {
  @Column(nullable = false, unique = true, length = 80)
  private String reference;

  @ManyToOne private Supplier supplier;
  @ManyToOne private PurchaseOrder purchaseOrder;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal landedCost;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal totalCost;

  @Column(nullable = false, length = 500)
  private String notes;
}
