package com.mogada.pos.auth.model;

public enum Role {
  ADMIN,
  MANAGER,
  CASHIER,
  INVENTORY,
  AUDITOR;

  public boolean canManage() {
    return this == ADMIN || this == MANAGER;
  }

  public boolean canSeeCost() {
    return this != CASHIER;
  }

  public boolean canReport() {
    return canManage() || this == AUDITOR;
  }
}
