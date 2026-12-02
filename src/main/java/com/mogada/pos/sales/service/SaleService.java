package com.mogada.pos.sales.service;

import com.mogada.pos.audit.service.AuditService;
import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.catalog.model.Product;
import com.mogada.pos.catalog.repository.ProductRepository;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.common.service.CommandService;
import com.mogada.pos.common.util.Amounts;
import com.mogada.pos.config.PosProperties;
import com.mogada.pos.inventory.service.StockLedger;
import com.mogada.pos.sales.dto.SaleDtos.*;
import com.mogada.pos.sales.model.*;
import com.mogada.pos.sales.model.Payment.Method;
import com.mogada.pos.sales.repository.*;
import com.mogada.pos.till.service.TillService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SaleService {
  private final SaleRepository sales;
  private final ReturnRepository returns;
  private final PaymentRepository payments;
  private final ProductRepository products;
  private final TillService tills;
  private final StockLedger ledger;
  private final PricingService pricing;
  private final CommandService commands;
  private final AuditService audit;
  private final PosProperties properties;
  private final JdbcTemplate jdbc;

  public SaleView checkout(CheckoutInput input, String key, Actor actor) {
    return commands.once(
        "sale:" + actor.id(),
        key,
        input,
        SaleView.class,
        () -> {
          var till = tills.lockOpen(input.tillId(), actor, false);
          Map<UUID, Product> locked =
              lock(input.lines().stream().map(LineInput::productId).toList());
          Quote quote = pricing.calculate(input.lines(), locked, actor);
          if (quote.total().compareTo(input.expectedTotal()) != 0)
            throw BusinessException.conflict(
                "Prices or tax changed. Refresh the quote before collecting payment.");
          Amounts.require(
              quote.discount().signum() == 0 || !input.discountReason().isBlank(),
              "A reason is required for discounts.");
          var sale = new Sale();
          sale.setReference(reference("S"));
          sale.setTill(till);
          sale.setCashier(actor.username());
          sale.setStoreName(properties.getStoreName());
          sale.setCurrency(properties.getCurrency());
          sale.setDiscountReason(input.discountReason().strip());
          sale.setNet(quote.net());
          sale.setTax(quote.tax());
          sale.setTotal(quote.total());
          sale.setDiscount(quote.discount());
          sale.setCost(BigDecimal.ZERO);
          for (QuoteLine item : quote.lines()) {
            Product product = locked.get(item.productId());
            BigDecimal cost = ledger.costToRemove(product, item.quantity());
            var line = new SaleLine();
            line.setSale(sale);
            line.setProduct(product);
            line.setName(item.name());
            line.setSku(item.sku());
            line.setUnit(item.unit());
            line.setQuantity(item.quantity());
            line.setUnitPrice(item.unitPrice());
            line.setTaxRate(item.taxRate());
            line.setDiscount(item.discount());
            line.setNet(item.net());
            line.setTax(item.tax());
            line.setCost(cost);
            sale.getLines().add(line);
            sale.setCost(sale.getCost().add(cost));
            line.timestamp(sale.getCreatedAt());
            ledger.post(
                product,
                item.quantity().negate(),
                cost.negate(),
                "SALE",
                sale.getReference(),
                "Checkout",
                BigDecimal.ZERO,
                actor,
                sale.getCreatedAt());
          }
          TenderResult tender = tender(input.payments(), quote.total(), true);
          sale.setChangeAmount(tender.change());
          for (Payment payment : tender.payments()) {
            payment.timestamp(sale.getCreatedAt());
            payment.setSale(sale);
            sale.getPayments().add(payment);
          }
          till.setExpectedCash(till.getExpectedCash().add(cash(tender.payments())));
          sales.saveAndFlush(sale);
          audit.record(
              actor.username(),
              "SALE_COMPLETED",
              sale.getId(),
              sale.getReference()
                  + "; total="
                  + sale.getTotal()
                  + "; discount reason="
                  + sale.getDiscountReason());
          return view(sale, actor);
        });
  }

  public ReturnView refund(UUID saleId, ReturnInput input, String key, Actor actor) {
    return commands.once(
        "return:" + actor.id(),
        key,
        Map.of("saleId", saleId, "input", input),
        ReturnView.class,
        () -> {
          var till = tills.lockOpen(input.tillId(), actor, false);
          var sale = sales.lockById(saleId).orElseThrow(() -> BusinessException.missing("Sale"));
          Amounts.require(
              input.lines().stream().map(ReturnLineInput::saleLineId).distinct().count()
                  == input.lines().size(),
              "Combine duplicate return lines.");
          Map<UUID, SaleLine> original = new HashMap<>();
          sale.getLines().forEach(l -> original.put(l.getId(), l));
          List<UUID> productIds =
              input.lines().stream()
                  .map(
                      l -> {
                        SaleLine old = original.get(l.saleLineId());
                        if (old == null)
                          throw BusinessException.invalid(
                              "A return line is not part of this sale.");
                        return old.getProduct().getId();
                      })
                  .toList();
          Map<UUID, Product> locked = lock(productIds);
          var ret = new SaleReturn();
          ret.setSale(sale);
          ret.setTill(till);
          ret.setReference(reference("R"));
          ret.setCashier(actor.username());
          ret.setReason(input.reason().strip());
          ret.setNet(Amounts.ZERO);
          ret.setTax(Amounts.ZERO);
          ret.setCost(BigDecimal.ZERO);
          for (ReturnLineInput item : input.lines()) {
            SaleLine old = original.get(item.saleLineId());
            var allocation = ReturnPricing.allocate(old, item.quantity());
            BigDecimal net = allocation.net(), tax = allocation.tax(), cost = allocation.cost();
            old.setReturnedQuantity(allocation.totalReturned());
            old.setReturnedNet(old.getReturnedNet().add(net));
            old.setReturnedTax(old.getReturnedTax().add(tax));
            old.setReturnedCost(old.getReturnedCost().add(cost));
            var line = new ReturnLine();
            line.setSaleReturn(ret);
            line.setOriginalLine(old);
            line.setQuantity(item.quantity());
            line.setRestock(item.restock());
            line.setNet(net);
            line.setTax(tax);
            line.setCost(cost);
            ret.getLines().add(line);
            ret.setNet(ret.getNet().add(net));
            ret.setTax(ret.getTax().add(tax));
            ret.setCost(ret.getCost().add(cost));
            line.timestamp(ret.getCreatedAt());
            ledger.post(
                locked.get(old.getProduct().getId()),
                item.restock() ? item.quantity() : BigDecimal.ZERO,
                item.restock() ? cost : BigDecimal.ZERO,
                item.restock() ? "RETURN" : "RETURN_DAMAGED",
                ret.getReference(),
                input.reason().strip(),
                item.restock() ? BigDecimal.ZERO : cost,
                actor,
                ret.getCreatedAt());
          }
          BigDecimal refundTotal = ret.getNet().add(ret.getTax());
          Amounts.require(
              refundTotal.signum() > 0,
              "This return rounds to zero. Combine it with a larger eligible return quantity.");
          TenderResult tender = tender(input.payments(), refundTotal, false);
          Map<Method, BigDecimal> remaining = new EnumMap<>(Method.class);
          sale.getPayments()
              .forEach(p -> remaining.merge(p.getMethod(), p.getAmount(), BigDecimal::add));
          payments
              .refunded(saleId)
              .forEach(
                  p -> remaining.merge(p.getMethod(), p.getAmount().negate(), BigDecimal::add));
          for (Payment payment : tender.payments()) {
            Amounts.require(
                payment
                        .getAmount()
                        .compareTo(remaining.getOrDefault(payment.getMethod(), BigDecimal.ZERO))
                    <= 0,
                "Refund tender exceeds the original remaining "
                    + payment.getMethod()
                    + " payment.");
            payment.timestamp(ret.getCreatedAt());
            payment.setSaleReturn(ret);
            ret.getPayments().add(payment);
          }
          BigDecimal cashRefund = cash(tender.payments());
          Amounts.require(
              till.getExpectedCash().compareTo(cashRefund) >= 0,
              "Not enough expected drawer cash for this refund. Record an approved paid-in first.");
          till.setExpectedCash(till.getExpectedCash().subtract(cashRefund));
          returns.saveAndFlush(ret);
          audit.record(
              actor.username(),
              "RETURN_COMPLETED",
              ret.getId(),
              ret.getReference() + "; original=" + sale.getReference() + "; " + input.reason());
          return returnView(ret);
        });
  }

  @Transactional(readOnly = true)
  public PageResult<SaleView> list(String query, int page, Actor actor) {
    String pattern =
        "%"
            + query
                .toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_")
            + "%";
    return PageResult.of(
        sales
            .search(
                actor.role().canReport() ? null : actor.username(),
                pattern,
                PageRequest.of(page, 25))
            .map(s -> view(s, actor)));
  }

  @Transactional(readOnly = true)
  public SaleView get(UUID id, Actor actor) {
    var s = accessible(id, actor);
    return view(s, actor);
  }

  @Transactional(readOnly = true)
  public List<ReturnView> returns(UUID id, Actor actor) {
    accessible(id, actor);
    return returns.findBySaleIdOrderByCreatedAtDesc(id).stream()
        .map(SaleService::returnView)
        .toList();
  }

  @Transactional(readOnly = true)
  public ReturnQuote quoteReturn(UUID id, ReturnQuoteInput input, Actor actor) {
    var sale = accessible(id, actor);
    Amounts.require(
        input.lines().stream().map(ReturnLineInput::saleLineId).distinct().count()
            == input.lines().size(),
        "Combine duplicate return lines.");
    BigDecimal net = BigDecimal.ZERO, tax = BigDecimal.ZERO;
    for (var item : input.lines()) {
      var old =
          sale.getLines().stream()
              .filter(l -> l.getId().equals(item.saleLineId()))
              .findFirst()
              .orElseThrow(
                  () -> BusinessException.invalid("A return line is not part of this sale."));
      var allocation = ReturnPricing.allocate(old, item.quantity());
      net = net.add(allocation.net());
      tax = tax.add(allocation.tax());
    }
    Map<Method, BigDecimal> available = new EnumMap<>(Method.class);
    sale.getPayments().forEach(p -> available.merge(p.getMethod(), p.getAmount(), BigDecimal::add));
    payments
        .refunded(id)
        .forEach(p -> available.merge(p.getMethod(), p.getAmount().negate(), BigDecimal::add));
    return new ReturnQuote(
        net,
        tax,
        net.add(tax),
        available.entrySet().stream()
            .map(e -> new AvailableTender(e.getKey().name(), e.getValue()))
            .toList());
  }

  @Transactional(readOnly = true)
  public PageResult<PaymentView> unreconciled(int page) {
    return PageResult.of(
        payments
            .findByStatusOrderByCreatedAtDesc("RECORDED_EXTERNAL", PageRequest.of(page, 25))
            .map(SaleService::paymentView));
  }

  @Transactional
  public PaymentView reconcile(UUID id, ReconcileInput input, Actor actor) {
    var p = payments.lockById(id).orElseThrow(() -> BusinessException.missing("Payment"));
    Amounts.require(
        p.getMethod() != Method.CASH && p.getReconciledAt() == null,
        "This payment does not need reconciliation.");
    p.setStatus("RECONCILED_MANUALLY");
    p.setReconciledAt(Instant.now());
    p.setReconciledBy(actor.username());
    p.setReconciliationNote(input.note().strip());
    audit.record(actor.username(), "PAYMENT_RECONCILED", id, input.note());
    return paymentView(p);
  }

  private Sale accessible(UUID id, Actor actor) {
    var s = sales.findById(id).orElseThrow(() -> BusinessException.missing("Sale"));
    if (!actor.role().canReport() && !s.getCashier().equals(actor.username()))
      throw BusinessException.forbidden("You may only view your own sales.");
    return s;
  }

  private Map<UUID, Product> lock(List<UUID> ids) {
    Map<UUID, Product> result = new LinkedHashMap<>();
    ids.stream()
        .distinct()
        .sorted()
        .forEach(
            id ->
                result.put(
                    id,
                    products.lockById(id).orElseThrow(() -> BusinessException.missing("Product"))));
    return result;
  }

  private String reference(String prefix) {
    return prefix
        + "-"
        + String.format(
            Locale.ROOT,
            "%09d",
            jdbc.queryForObject("select nextval('receipt_sequence')", Long.class));
  }

  private record TenderResult(List<Payment> payments, BigDecimal change) {}

  private TenderResult tender(List<TenderInput> input, BigDecimal total, boolean allowChange) {
    Amounts.require(
        input.stream().map(TenderInput::method).distinct().count() == input.size(),
        "Use at most one payment per tender type.");
    BigDecimal offered =
        input.stream().map(TenderInput::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal change = offered.subtract(total);
    Amounts.require(
        change.signum() >= 0 && (allowChange || change.signum() == 0),
        "Payments must cover the exact amount due; only sale cash may include change.");
    BigDecimal cashOffered =
        input.stream()
            .filter(p -> p.method() == Method.CASH)
            .map(TenderInput::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    Amounts.require(
        change.compareTo(cashOffered) <= 0
            && (change.signum() == 0 || cashOffered.compareTo(change) > 0),
        "Electronic tenders cannot be overpaid or converted to cash change.");
    List<Payment> result = new ArrayList<>();
    for (TenderInput item : input) {
      if (item.method() != Method.CASH)
        Amounts.require(
            item.confirmed()
                && item.externalReference() != null
                && !item.externalReference().isBlank(),
            "Confirm the external terminal payment/refund and enter its unique reference.");
      var p = new Payment();
      p.setMethod(item.method());
      p.setAmount(item.method() == Method.CASH ? item.amount().subtract(change) : item.amount());
      p.setExternalReference(
          item.method() == Method.CASH ? null : item.externalReference().strip());
      p.setStatus(item.method() == Method.CASH ? "CONFIRMED" : "RECORDED_EXTERNAL");
      result.add(p);
    }
    return new TenderResult(result, change);
  }

  private BigDecimal cash(List<Payment> list) {
    return list.stream()
        .filter(p -> p.getMethod() == Method.CASH)
        .map(Payment::getAmount)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static ReturnView returnView(SaleReturn r) {
    return new ReturnView(
        r.getId(),
        r.getSale().getId(),
        r.getReference(),
        r.getReason(),
        r.getNet(),
        r.getTax(),
        r.getNet().add(r.getTax()),
        r.getCreatedAt());
  }

  public static PaymentView paymentView(Payment p) {
    return new PaymentView(
        p.getId(),
        p.getMethod().name(),
        p.getAmount(),
        p.getExternalReference(),
        p.getStatus(),
        p.getSaleReturn() != null,
        p.getSaleReturn() != null ? p.getSaleReturn().getReference() : p.getSale().getReference(),
        p.getCreatedAt(),
        p.getReconciledBy(),
        p.getReconciliationNote());
  }

  private static SaleView view(Sale s, Actor actor) {
    boolean cost = actor.role().canReport();
    return new SaleView(
        s.getId(),
        s.getReference(),
        s.getStoreName(),
        s.getCurrency(),
        s.getCashier(),
        s.getTill().getRegister().getName(),
        s.getCreatedAt(),
        s.getNet(),
        s.getDiscount(),
        s.getTax(),
        s.getTotal(),
        cost ? s.getCost() : null,
        s.getChangeAmount(),
        s.getLines().stream()
            .map(
                l ->
                    new LineView(
                        l.getId(),
                        l.getProduct().getId(),
                        l.getName(),
                        l.getSku(),
                        l.getUnit(),
                        l.getQuantity(),
                        l.getUnitPrice(),
                        l.getDiscount(),
                        l.getNet(),
                        l.getTax(),
                        cost ? l.getCost() : null,
                        l.getReturnedQuantity()))
            .toList(),
        s.getPayments().stream().map(SaleService::paymentView).toList());
  }
}
