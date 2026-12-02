package com.mogada.pos.catalog.model;

import com.mogada.pos.common.model.BaseEntity;
import com.mogada.pos.common.util.Amounts;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "product")
public class Product extends BaseEntity {
  @Version private long version;

  @Column(nullable = false, unique = true, length = 50)
  private String sku;

  @Column(nullable = false, length = 150)
  private String name;

  @Column(nullable = false, length = 80)
  private String category;

  @Column(nullable = false, length = 20)
  private String unit;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(
      name = "product_barcode",
      joinColumns = @JoinColumn(name = "product_id"),
      uniqueConstraints = @UniqueConstraint(columnNames = "barcode"))
  @Column(name = "barcode", nullable = false, length = 80)
  private Set<String> barcodes = new LinkedHashSet<>();

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal sellingPrice = Amounts.ZERO;

  @Column(nullable = false, precision = 5, scale = 2)
  private BigDecimal taxRate = Amounts.ZERO;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal quantity = BigDecimal.ZERO;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal inventoryValue = BigDecimal.ZERO;

  @Column(nullable = false, precision = 19, scale = 3)
  private BigDecimal reorderLevel = BigDecimal.ZERO;

  @Column(nullable = false)
  private boolean active = true;

  public BigDecimal averageCost() {
    return Amounts.average(inventoryValue, quantity);
  }
}
