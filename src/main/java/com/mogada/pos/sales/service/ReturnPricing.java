package com.mogada.pos.sales.service;

import com.mogada.pos.common.util.Amounts;
import com.mogada.pos.sales.model.SaleLine;
import java.math.BigDecimal;

public final class ReturnPricing {
  private ReturnPricing() {}

  public record Allocation(
      BigDecimal totalReturned, BigDecimal net, BigDecimal tax, BigDecimal cost) {}

  public static Allocation allocate(SaleLine old, BigDecimal quantity) {
    BigDecimal totalReturned = old.getReturnedQuantity().add(quantity);
    Amounts.require(
        quantity.signum() > 0 && totalReturned.compareTo(old.getQuantity()) <= 0,
        "Return exceeds the remaining eligible quantity for " + old.getName() + ".");
    boolean last = totalReturned.compareTo(old.getQuantity()) == 0;
    BigDecimal net =
        last
            ? old.getNet().subtract(old.getReturnedNet())
            : Amounts.money(Amounts.portion(old.getNet(), totalReturned, old.getQuantity()))
                .subtract(old.getReturnedNet());
    BigDecimal tax =
        last
            ? old.getTax().subtract(old.getReturnedTax())
            : Amounts.money(Amounts.portion(old.getTax(), totalReturned, old.getQuantity()))
                .subtract(old.getReturnedTax());
    BigDecimal cost =
        last
            ? old.getCost().subtract(old.getReturnedCost())
            : Amounts.portion(old.getCost(), totalReturned, old.getQuantity())
                .subtract(old.getReturnedCost());
    return new Allocation(totalReturned, net, tax, cost);
  }
}
