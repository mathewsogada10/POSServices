package com.mogada.pos.inventory.controller;

import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.inventory.dto.InventoryDtos.*;
import com.mogada.pos.inventory.service.InventoryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','INVENTORY')")
public class InventoryController {
  private final InventoryService inventory;

  @PostMapping("/receipts")
  ReceiptView receive(
      @Valid @RequestBody ReceiptInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return inventory.receive(input, key, actor);
  }

  @PostMapping("/adjustments")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  MovementView adjust(
      @Valid @RequestBody AdjustmentInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return inventory.adjust(input, key, actor);
  }

  @GetMapping("/movements")
  PageResult<MovementView> movements(
      @RequestParam(required = false) UUID productId,
      @RequestParam(defaultValue = "0") @Min(0) int page) {
    return inventory.movements(productId, page);
  }

  @GetMapping("/counts")
  PageResult<CountView> counts(@RequestParam(defaultValue = "0") @Min(0) int page) {
    return inventory.counts(page);
  }

  @PostMapping("/counts")
  CountView count(
      @Valid @RequestBody CountInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return inventory.count(input, key, actor);
  }

  @PostMapping("/counts/{id}/approve")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  CountView approve(
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return inventory.approve(id, key, actor);
  }
}
