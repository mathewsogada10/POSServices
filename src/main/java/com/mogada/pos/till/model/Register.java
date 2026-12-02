package com.mogada.pos.till.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "register")
public class Register extends BaseEntity {
  @Column(nullable = false, unique = true, length = 80)
  private String name;
}
