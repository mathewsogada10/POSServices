package com.mogada.pos.inventory.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "stock_count")
public class StockCount extends BaseEntity {
  @Column(nullable = false, length = 100)
  private String reference;

  @Column(nullable = false, length = 500)
  private String reason;

  @Column(nullable = false, length = 50)
  private String countedBy;

  @Column(length = 50)
  private String approvedBy;

  private Instant approvedAt;

  @OneToMany(mappedBy = "count", cascade = CascadeType.ALL)
  private List<StockCountLine> lines = new ArrayList<>();
}
