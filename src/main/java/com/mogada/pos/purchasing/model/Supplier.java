package com.mogada.pos.purchasing.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "supplier")
public class Supplier extends BaseEntity {
  @Column(nullable = false, unique = true, length = 100)
  private String name;

  @Column(nullable = false, length = 150)
  private String contact = "";
}
