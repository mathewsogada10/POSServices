package com.mogada.pos.sales.model;

import com.mogada.pos.common.model.BaseEntity;
import com.mogada.pos.till.model.TillSession;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "sale")
public class Sale extends BaseEntity {
  @Column(nullable = false, unique = true, length = 50)
  private String reference;

  @ManyToOne(optional = false)
  private TillSession till;

  @Column(nullable = false, length = 50)
  private String cashier;

  @Column(nullable = false, length = 100)
  private String storeName;

  @Column(nullable = false, length = 3)
  private String currency;

  @Column(nullable = false, length = 500)
  private String discountReason = "";

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal net;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal discount;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal tax;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal total;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal cost;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal changeAmount;

  @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL)
  private List<SaleLine> lines = new ArrayList<>();

  @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL)
  private List<Payment> payments = new ArrayList<>();
}
