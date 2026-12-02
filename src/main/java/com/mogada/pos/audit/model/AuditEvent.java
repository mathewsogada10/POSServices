package com.mogada.pos.audit.model;

import com.mogada.pos.common.model.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "audit_event")
public class AuditEvent extends BaseEntity {
  @Column(nullable = false, length = 50)
  private String actor;

  @Column(nullable = false, length = 50)
  private String action;

  @Column(nullable = false, length = 100)
  private String reference;

  @Column(nullable = false, length = 2000)
  private String detail;
}
