package com.mogada.pos.inventory.service;

import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.catalog.model.Product;
import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.common.util.Amounts;
import com.mogada.pos.inventory.dto.InventoryDtos.MovementView;
import com.mogada.pos.inventory.model.StockMovement;
import com.mogada.pos.inventory.repository.MovementRepository;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class StockLedger {
  private final MovementRepository movements;

  @Transactional(propagation = Propagation.MANDATORY)
  public StockMovement post(
      Product product,
      BigDecimal quantity,
      BigDecimal value,
      String type,
      String reference,
      String notes,
      BigDecimal loss,
      Actor actor) {
    return post(product, quantity, value, type, reference, notes, loss, actor, Instant.now());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public StockMovement post(
      Product product,
      BigDecimal quantity,
      BigDecimal value,
      String type,
      String reference,
      String notes,
      BigDecimal loss,
      Actor actor,
      Instant timestamp) {
    BigDecimal balance = product.getQuantity().add(quantity);
    BigDecimal inventoryValue = Amounts.cost(product.getInventoryValue().add(value));
    if (balance.signum() < 0 || inventoryValue.signum() < 0)
      throw BusinessException.conflict(
          "Insufficient stock for " + product.getName() + ". Refresh stock and retry.");
    if (balance.signum() == 0 && inventoryValue.signum() != 0)
      throw new IllegalStateException("Zero stock cannot retain inventory value");
    product.setQuantity(balance);
    product.setInventoryValue(inventoryValue);
    var m = new StockMovement();
    m.setProduct(product);
    m.setType(type);
    m.setReference(reference);
    m.setNotes(notes);
    m.timestamp(timestamp);
    m.setActor(actor.username());
    m.setQuantity(quantity);
    m.setValueChange(Amounts.cost(value));
    m.setLossValue(Amounts.cost(loss));
    m.setBalanceAfter(balance);
    m.setValueAfter(inventoryValue);
    return movements.save(m);
  }

  public BigDecimal costToRemove(Product product, BigDecimal quantity) {
    if (quantity.compareTo(product.getQuantity()) > 0)
      throw BusinessException.conflict("Insufficient stock for " + product.getName() + ".");
    return quantity.compareTo(product.getQuantity()) == 0
        ? product.getInventoryValue()
        : Amounts.portion(product.getInventoryValue(), quantity, product.getQuantity());
  }

  public static MovementView view(StockMovement m) {
    return new MovementView(
        m.getId(),
        m.getProduct().getId(),
        m.getProduct().getName(),
        m.getProduct().getSku(),
        m.getType(),
        m.getReference(),
        m.getNotes(),
        m.getActor(),
        m.getQuantity(),
        m.getValueChange(),
        m.getLossValue(),
        m.getBalanceAfter(),
        m.getCreatedAt());
  }
}
