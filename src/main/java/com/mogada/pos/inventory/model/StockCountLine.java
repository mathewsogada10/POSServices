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
@Table(name = "stock_count_line")
public class StockCountLine extends BaseEntity {
  @ManyToOne(optional = false)
  private StockCount count;

  @ManyToOne(optional = false)
  private Product product;

  @Column(nullable = false)
  private long productVersion;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal expected;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal counted;
}
