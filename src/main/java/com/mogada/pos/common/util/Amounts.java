package com.mogada.pos.common.util;

import com.mogada.pos.common.exception.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Amounts {
  public static final BigDecimal ZERO = new BigDecimal("0.00");

  private Amounts() {}

  public static BigDecimal money(BigDecimal v) {
    return v.setScale(2, RoundingMode.HALF_UP);
  }

  public static BigDecimal cost(BigDecimal v) {
    return v.setScale(6, RoundingMode.HALF_UP);
  }

  public static BigDecimal average(BigDecimal value, BigDecimal quantity) {
    return quantity.signum() == 0
        ? cost(BigDecimal.ZERO)
        : value.divide(quantity, 6, RoundingMode.HALF_UP);
  }

  public static BigDecimal portion(
      BigDecimal total, BigDecimal quantity, BigDecimal originalQuantity) {
    return total.multiply(quantity).divide(originalQuantity, 6, RoundingMode.HALF_UP);
  }

  public static void require(boolean condition, String message) {
    if (!condition) throw BusinessException.invalid(message);
  }
}
