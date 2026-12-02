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
@Table(name = "sale_return")
public class SaleReturn extends BaseEntity {
  @ManyToOne(optional = false)
  private Sale sale;

  @ManyToOne(optional = false)
  private TillSession till;

  @Column(nullable = false, unique = true, length = 50)
  private String reference;

  @Column(nullable = false, length = 500)
  private String reason;

  @Column(nullable = false, length = 50)
  private String cashier;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal net;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal tax;

  @Column(nullable = false, precision = 24, scale = 6)
  private BigDecimal cost;

  @OneToMany(mappedBy = "saleReturn", cascade = CascadeType.ALL)
  private List<ReturnLine> lines = new ArrayList<>();

  @OneToMany(mappedBy = "saleReturn", cascade = CascadeType.ALL)
  private List<Payment> payments = new ArrayList<>();
}
