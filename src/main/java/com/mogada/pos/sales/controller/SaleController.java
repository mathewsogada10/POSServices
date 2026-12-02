package com.mogada.pos.sales.controller;

import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.sales.dto.SaleDtos.*;
import com.mogada.pos.sales.service.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sales")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER','AUDITOR')")
public class SaleController {
  private final SaleService sales;
  private final PricingService pricing;
  private final com.mogada.pos.common.service.CommandService commands;

  @PostMapping("/quote")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
  Quote quote(@Valid @RequestBody QuoteInput input, @AuthenticationPrincipal Actor actor) {
    return pricing.quote(input.lines(), actor);
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
  SaleView checkout(
      @Valid @RequestBody CheckoutInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return sales.checkout(input, key, actor);
  }

  @GetMapping
  PageResult<SaleView> list(
      @RequestParam(defaultValue = "") @Size(max = 50) String q,
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @AuthenticationPrincipal Actor actor) {
    return sales.list(q, page, actor);
  }

  @GetMapping("/{id}")
  SaleView get(@PathVariable UUID id, @AuthenticationPrincipal Actor actor) {
    return sales.get(id, actor);
  }

  @GetMapping("/{id}/returns")
  List<ReturnView> returns(@PathVariable UUID id, @AuthenticationPrincipal Actor actor) {
    return sales.returns(id, actor);
  }

  @PostMapping("/{id}/return-quote")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  ReturnQuote quoteReturn(
      @PathVariable UUID id,
      @Valid @RequestBody ReturnQuoteInput input,
      @AuthenticationPrincipal Actor actor) {
    return sales.quoteReturn(id, input, actor);
  }

  @PostMapping("/{id}/returns")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  ReturnView refund(
      @PathVariable UUID id,
      @Valid @RequestBody ReturnInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return sales.refund(id, input, key, actor);
  }

  @GetMapping("/payments/unreconciled")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER','AUDITOR')")
  PageResult<PaymentView> unreconciled(@RequestParam(defaultValue = "0") @Min(0) int page) {
    return sales.unreconciled(page);
  }

  @PostMapping("/payments/{id}/reconcile")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  PaymentView reconcile(
      @PathVariable UUID id,
      @Valid @RequestBody ReconcileInput input,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @AuthenticationPrincipal Actor actor) {
    return commands.once(
        "payment-reconcile:" + id + ":" + actor.id(),
        key,
        input,
        PaymentView.class,
        () -> sales.reconcile(id, input, actor));
  }
}
