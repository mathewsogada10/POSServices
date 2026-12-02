package com.mogada.pos.inventory.service;

import com.mogada.pos.audit.service.AuditService;
import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.auth.model.Role;
import com.mogada.pos.catalog.model.Product;
import com.mogada.pos.catalog.repository.ProductRepository;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.common.service.CommandService;
import com.mogada.pos.common.util.Amounts;
import com.mogada.pos.inventory.dto.InventoryDtos.*;
import com.mogada.pos.inventory.model.*;
import com.mogada.pos.inventory.repository.*;
import com.mogada.pos.purchasing.model.*;
import com.mogada.pos.purchasing.repository.*;
import java.math.*;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InventoryService {
  private final ProductRepository products;
  private final ReceiptRepository receipts;
  private final CountRepository counts;
  private final MovementRepository movements;
  private final SupplierRepository suppliers;
  private final PurchaseRepository orders;
  private final StockLedger ledger;
  private final CommandService commands;
  private final AuditService audit;

  public ReceiptView receive(ReceiptInput input, String key, Actor actor) {
    return commands.once(
        "receipt:" + actor.id(),
        key,
        input,
        ReceiptView.class,
        () -> {
          unique(input.lines().stream().map(ReceiptLine::productId).toList());
          PurchaseOrder order =
              input.purchaseOrderId() == null
                  ? null
                  : orders
                      .lockById(input.purchaseOrderId())
                      .orElseThrow(() -> BusinessException.missing("Purchase order"));
          if (order != null
              && order.getStatus() != PurchaseOrder.Status.ORDERED
              && order.getStatus() != PurchaseOrder.Status.PARTIAL)
            throw BusinessException.invalid(
                "Only ordered or partially received orders can receive stock.");
          var receipt = new GoodsReceipt();
          receipt.setReference(input.reference().strip());
          receipt.setLandedCost(input.landedCost());
          receipt.setNotes(input.notes().strip());
          receipt.setPurchaseOrder(order);
          if (input.supplierId() != null)
            receipt.setSupplier(
                suppliers
                    .findById(input.supplierId())
                    .orElseThrow(() -> BusinessException.missing("Supplier")));
          if (order != null) {
            if (receipt.getSupplier() != null
                && !receipt.getSupplier().getId().equals(order.getSupplier().getId()))
              throw BusinessException.invalid(
                  "Receipt supplier does not match the purchase order.");
            receipt.setSupplier(order.getSupplier());
          }
          BigDecimal base =
              input.lines().stream()
                  .map(l -> Amounts.cost(l.quantity().multiply(l.unitCost())))
                  .reduce(BigDecimal.ZERO, BigDecimal::add);
          Amounts.require(
              base.signum() > 0 || input.landedCost().signum() == 0,
              "Freight requires a nonzero purchase value for proportional allocation.");
          BigDecimal remainingFreight = input.landedCost();
          List<ReceiptLine> sorted =
              input.lines().stream().sorted(Comparator.comparing(ReceiptLine::productId)).toList();
          for (int i = 0; i < sorted.size(); i++) {
            ReceiptLine line = sorted.get(i);
            Product p = lock(line.productId());
            Amounts.require(p.isActive(), "Archived products cannot receive stock.");
            if (order != null) {
              PurchaseLine poLine =
                  order.getLines().stream()
                      .filter(l -> l.getProduct().getId().equals(p.getId()))
                      .findFirst()
                      .orElseThrow(
                          () ->
                              BusinessException.invalid(
                                  "A receipt product does not belong to this purchase order."));
              Amounts.require(
                  poLine.getReceived().add(line.quantity()).compareTo(poLine.getQuantity()) <= 0,
                  "Received quantity exceeds the order balance for " + p.getName() + ".");
              poLine.setReceived(poLine.getReceived().add(line.quantity()));
            }
            BigDecimal value = Amounts.cost(line.quantity().multiply(line.unitCost()));
            BigDecimal freight =
                i == sorted.size() - 1
                    ? remainingFreight
                    : base.signum() == 0
                        ? BigDecimal.ZERO
                        : input.landedCost().multiply(value).divide(base, 6, RoundingMode.DOWN);
            remainingFreight = remainingFreight.subtract(freight);
            ledger.post(
                p,
                line.quantity(),
                value.add(freight),
                "RECEIPT",
                receipt.getReference(),
                receipt.getNotes(),
                BigDecimal.ZERO,
                actor,
                receipt.getCreatedAt());
          }
          if (order != null)
            order.setStatus(
                order.getLines().stream()
                        .allMatch(l -> l.getReceived().compareTo(l.getQuantity()) == 0)
                    ? PurchaseOrder.Status.RECEIVED
                    : PurchaseOrder.Status.PARTIAL);
          receipt.setTotalCost(Amounts.cost(base.add(input.landedCost())));
          receipts.saveAndFlush(receipt);
          audit.record(
              actor.username(),
              "STOCK_RECEIVED",
              receipt.getId(),
              receipt.getReference() + "; value=" + receipt.getTotalCost());
          return new ReceiptView(
              receipt.getId(),
              receipt.getReference(),
              receipt.getTotalCost(),
              input.lines().size());
        });
  }

  public MovementView adjust(AdjustmentInput input, String key, Actor actor) {
    return commands.once(
        "adjust:" + actor.id(),
        key,
        input,
        MovementView.class,
        () -> {
          Product product = lock(input.productId());
          BigDecimal cost = ledger.costToRemove(product, input.quantity());
          var movement =
              ledger.post(
                  product,
                  input.quantity().negate(),
                  cost.negate(),
                  input.type(),
                  "ADJ-" + UUID.randomUUID(),
                  input.reason().strip(),
                  cost,
                  actor);
          audit.record(
              actor.username(),
              "STOCK_WRITEOFF",
              movement.getId(),
              input.type() + ": " + input.reason());
          return StockLedger.view(movement);
        });
  }

  @Transactional(readOnly = true)
  public PageResult<MovementView> movements(UUID productId, int page) {
    return PageResult.of(
        movements.list(productId, PageRequest.of(page, 25)).map(StockLedger::view));
  }

  @Transactional(readOnly = true)
  public PageResult<CountView> counts(int page) {
    return PageResult.of(
        counts
            .findAllByOrderByCreatedAtDesc(PageRequest.of(page, 25))
            .map(InventoryService::countView));
  }

  public CountView count(CountInput input, String key, Actor actor) {
    return commands.once(
        "count:" + actor.id(),
        key,
        input,
        CountView.class,
        () -> {
          unique(input.lines().stream().map(CountLineInput::productId).toList());
          var count = new StockCount();
          count.setReference(input.reference().strip());
          count.setReason(input.reason().strip());
          count.setCountedBy(actor.username());
          for (CountLineInput line :
              input.lines().stream()
                  .sorted(Comparator.comparing(CountLineInput::productId))
                  .toList()) {
            Product product = lock(line.productId());
            if (product.getVersion() != line.version())
              throw BusinessException.conflict(
                  "Stock changed while counting " + product.getName() + ". Refresh and recount.");
            Amounts.require(
                product.getQuantity().signum() > 0 || line.counted().signum() == 0,
                "Use a costed receipt to establish stock for an item with no remaining stock.");
            var item = new StockCountLine();
            item.setCount(count);
            item.setProduct(product);
            item.setProductVersion(product.getVersion());
            item.setExpected(product.getQuantity());
            item.setCounted(line.counted());
            count.getLines().add(item);
          }
          counts.save(count);
          audit.record(actor.username(), "COUNT_CREATED", count.getId(), count.getReason());
          return countView(count);
        });
  }

  public CountView approve(UUID id, String key, Actor actor) {
    return commands.once(
        "count-approve:" + actor.id(),
        key,
        Map.of("id", id),
        CountView.class,
        () -> {
          var count =
              counts.lockById(id).orElseThrow(() -> BusinessException.missing("Stock count"));
          Amounts.require(count.getApprovedAt() == null, "This count is already approved.");
          Amounts.require(
              !count.getCountedBy().equals(actor.username()) || actor.role() == Role.ADMIN,
              "A different manager must approve this count. An owner/admin may explicitly override separation of duties.");
          for (StockCountLine line :
              count.getLines().stream()
                  .sorted(Comparator.comparing(l -> l.getProduct().getId()))
                  .toList()) {
            Product product = lock(line.getProduct().getId());
            if (product.getVersion() != line.getProductVersion())
              throw BusinessException.conflict(
                  "Stock changed after this count. Recount before approval.");
            BigDecimal delta = line.getCounted().subtract(line.getExpected());
            if (delta.signum() != 0) {
              BigDecimal value =
                  delta.signum() < 0
                      ? ledger.costToRemove(product, delta.negate()).negate()
                      : Amounts.cost(delta.multiply(product.averageCost()));
              ledger.post(
                  product,
                  delta,
                  value,
                  "COUNT",
                  count.getReference(),
                  count.getReason(),
                  value.signum() < 0 ? value.negate() : BigDecimal.ZERO,
                  actor);
            }
          }
          count.setApprovedAt(Instant.now());
          count.setApprovedBy(actor.username());
          audit.record(
              actor.username(),
              "COUNT_APPROVED",
              id,
              "Counter=" + count.getCountedBy() + "; " + count.getReason());
          return countView(count);
        });
  }

  private Product lock(UUID id) {
    return products.lockById(id).orElseThrow(() -> BusinessException.missing("Product"));
  }

  private void unique(List<UUID> ids) {
    Amounts.require(
        ids.stream().distinct().count() == ids.size(), "Combine duplicate products into one line.");
  }

  private static CountView countView(StockCount c) {
    return new CountView(
        c.getId(),
        c.getReference(),
        c.getReason(),
        c.getCountedBy(),
        c.getApprovedBy(),
        c.getCreatedAt(),
        c.getApprovedAt(),
        c.getLines().stream()
            .map(
                l ->
                    new CountLineView(
                        l.getProduct().getId(),
                        l.getProduct().getName(),
                        l.getExpected(),
                        l.getCounted()))
            .toList());
  }
}
