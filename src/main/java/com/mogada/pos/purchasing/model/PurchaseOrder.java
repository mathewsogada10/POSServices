package com.mogada.pos.purchasing.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "purchase_order")
public class PurchaseOrder extends BaseEntity {
  public enum Status {
    DRAFT,
    ORDERED,
    PARTIAL,
    RECEIVED,
    CANCELLED
  }

  @Column(nullable = false, unique = true, length = 50)
  private String reference;

  @ManyToOne(optional = false)
  private Supplier supplier;

  private LocalDate expectedDate;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private Status status = Status.DRAFT;

  @Column(nullable = false, length = 500)
  private String notes = "";

  @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
  private List<PurchaseLine> lines = new ArrayList<>();
}
