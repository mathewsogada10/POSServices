package com.mogada.pos.purchasing.controller;

import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.purchasing.dto.PurchaseDtos.*;
import com.mogada.pos.purchasing.service.PurchaseService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/purchasing")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','INVENTORY')")
public class PurchaseController {
  private final PurchaseService purchasing;
  private final com.mogada.pos.common.service.CommandService commands;

  @GetMapping("/suppliers")
  PageResult<SupplierView> suppliers(
      @RequestParam(defaultValue = "") @Size(max = 150) String q,
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
    return purchasing.suppliers(q.strip(), page, size);
  }

  @PostMapping("/suppliers")
  SupplierView supplier(
      @Valid @RequestBody SupplierInput input,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @AuthenticationPrincipal Actor actor) {
    return commands.once(
        "supplier-create:" + actor.id(),
        key,
        input,
        SupplierView.class,
        () -> purchasing.supplier(input, actor));
  }

  @GetMapping("/orders")
  PageResult<OrderView> orders(@RequestParam(defaultValue = "0") @Min(0) int page) {
    return purchasing.list(page);
  }

  @PostMapping("/orders")
  OrderView create(
      @Valid @RequestBody OrderInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return purchasing.create(input, key, actor);
  }

  @PostMapping("/orders/{id}/{action:order|cancel}")
  OrderView transition(
      @PathVariable UUID id,
      @PathVariable String action,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return purchasing.transition(id, action, key, actor);
  }
}
