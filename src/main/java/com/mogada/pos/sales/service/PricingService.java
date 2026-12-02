package com.mogada.pos.sales.service;

import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.catalog.model.Product;
import com.mogada.pos.catalog.repository.ProductRepository;
import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.common.util.Amounts;
import com.mogada.pos.sales.dto.SaleDtos.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PricingService {
  private final ProductRepository products;

  @Transactional(readOnly = true)
  public Quote quote(List<LineInput> input, Actor actor) {
    return calculate(
        input,
        products.findAllById(input.stream().map(LineInput::productId).toList()).stream()
            .collect(Collectors.toMap(Product::getId, Function.identity())),
        actor);
  }

  public Quote calculate(List<LineInput> input, Map<UUID, Product> catalog, Actor actor) {
    Amounts.require(
        input.stream().map(LineInput::productId).distinct().count() == input.size(),
        "Combine duplicate products into one cart line.");
    List<QuoteLine> lines = new ArrayList<>();
    BigDecimal subtotal = Amounts.ZERO,
        discounts = Amounts.ZERO,
        net = Amounts.ZERO,
        tax = Amounts.ZERO;
    for (LineInput item : input) {
      Product p = catalog.get(item.productId());
      if (p == null) throw BusinessException.missing("Product");
      Amounts.require(p.isActive(), p.getName() + " is archived.");
      Amounts.require(
          p.getQuantity().compareTo(item.quantity()) >= 0,
          "Not enough available stock for " + p.getName() + ".");
      if (item.discount().signum() > 0 && !actor.role().canManage())
        throw BusinessException.forbidden("Only a manager may apply a discount.");
      BigDecimal base = Amounts.money(p.getSellingPrice().multiply(item.quantity()));
      Amounts.require(
          item.discount().compareTo(base) < 0, "The discount must be less than the line value.");
      BigDecimal lineNet = base.subtract(item.discount());
      BigDecimal lineTax = Amounts.money(lineNet.multiply(p.getTaxRate()).movePointLeft(2));
      lines.add(
          new QuoteLine(
              p.getId(),
              p.getName(),
              p.getSku(),
              p.getUnit(),
              item.quantity(),
              p.getSellingPrice(),
              p.getTaxRate(),
              item.discount(),
              lineNet,
              lineTax,
              lineNet.add(lineTax)));
      subtotal = subtotal.add(base);
      discounts = discounts.add(item.discount());
      net = net.add(lineNet);
      tax = tax.add(lineTax);
    }
    return new Quote(lines, subtotal, discounts, net, tax, net.add(tax));
  }
}
