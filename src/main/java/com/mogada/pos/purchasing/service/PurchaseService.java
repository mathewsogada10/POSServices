package com.mogada.pos.purchasing.service;

import com.mogada.pos.audit.service.AuditService;
import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.catalog.repository.ProductRepository;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.common.service.CommandService;
import com.mogada.pos.common.util.SearchText;
import com.mogada.pos.purchasing.dto.PurchaseDtos.*;
import com.mogada.pos.purchasing.model.*;
import com.mogada.pos.purchasing.repository.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PurchaseService {
  private final SupplierRepository suppliers;
  private final PurchaseRepository orders;
  private final ProductRepository products;
  private final CommandService commands;
  private final AuditService audit;

  @Transactional(readOnly = true)
  public PageResult<SupplierView> suppliers(String query, int page, int size) {
    return PageResult.of(
        suppliers
            .search(
                SearchText.containsPattern(query),
                PageRequest.of(page, size, Sort.by("name", "id")))
            .map(s -> new SupplierView(s.getId(), s.getName(), s.getContact())));
  }

  @Transactional
  public SupplierView supplier(SupplierInput input, Actor actor) {
    var s = new Supplier();
    s.setName(input.name().strip());
    s.setContact(input.contact().strip());
    suppliers.saveAndFlush(s);
    audit.record(actor.username(), "SUPPLIER_CREATED", s.getId(), s.getName());
    return new SupplierView(s.getId(), s.getName(), s.getContact());
  }

  @Transactional(readOnly = true)
  public PageResult<OrderView> list(int page) {
    return PageResult.of(
        orders.findAllByOrderByCreatedAtDesc(PageRequest.of(page, 25)).map(PurchaseService::view));
  }

  public OrderView create(OrderInput input, String key, Actor actor) {
    return commands.once(
        "purchase:" + actor.id(),
        key,
        input,
        OrderView.class,
        () -> {
          if (input.lines().stream().map(LineInput::productId).distinct().count()
              != input.lines().size())
            throw BusinessException.invalid("Combine duplicate products into one order line.");
          var order = new PurchaseOrder();
          order.setReference(input.reference().strip());
          order.setSupplier(
              suppliers
                  .findById(input.supplierId())
                  .orElseThrow(() -> BusinessException.missing("Supplier")));
          order.setExpectedDate(input.expectedDate());
          order.setNotes(input.notes().strip());
          input
              .lines()
              .forEach(
                  line -> {
                    var p =
                        products
                            .findById(line.productId())
                            .orElseThrow(() -> BusinessException.missing("Product"));
                    if (!p.isActive())
                      throw BusinessException.invalid("Archived products cannot be ordered.");
                    var item = new PurchaseLine();
                    item.setOrder(order);
                    item.setProduct(p);
                    item.setQuantity(line.quantity());
                    item.setUnitCost(line.unitCost());
                    order.getLines().add(item);
                  });
          orders.save(order);
          audit.record(actor.username(), "PURCHASE_CREATED", order.getId(), order.getReference());
          return view(order);
        });
  }

  public OrderView transition(UUID id, String action, String key, Actor actor) {
    return commands.once(
        "purchase-state:" + actor.id(),
        key,
        Map.of("id", id, "action", action),
        OrderView.class,
        () -> {
          var order =
              orders.lockById(id).orElseThrow(() -> BusinessException.missing("Purchase order"));
          if (action.equals("order") && order.getStatus() == PurchaseOrder.Status.DRAFT)
            order.setStatus(PurchaseOrder.Status.ORDERED);
          else if (action.equals("cancel")
              && (order.getStatus() == PurchaseOrder.Status.DRAFT
                  || order.getStatus() == PurchaseOrder.Status.ORDERED))
            order.setStatus(PurchaseOrder.Status.CANCELLED);
          else
            throw BusinessException.invalid(
                "This transition is not allowed for the current purchase order state.");
          audit.record(actor.username(), "PURCHASE_STATE", id, order.getStatus().name());
          return view(order);
        });
  }

  public static OrderView view(PurchaseOrder o) {
    return new OrderView(
        o.getId(),
        o.getReference(),
        o.getSupplier().getId(),
        o.getSupplier().getName(),
        o.getExpectedDate(),
        o.getStatus().name(),
        o.getNotes(),
        o.getCreatedAt(),
        o.getLines().stream()
            .map(
                l ->
                    new LineView(
                        l.getId(),
                        l.getProduct().getId(),
                        l.getProduct().getName(),
                        l.getProduct().getSku(),
                        l.getQuantity(),
                        l.getReceived(),
                        l.getUnitCost()))
            .toList());
  }
}
