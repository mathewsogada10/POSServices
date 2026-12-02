package com.mogada.pos.till.controller;

import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.till.dto.TillDtos.*;
import com.mogada.pos.till.service.TillService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tills")
@RequiredArgsConstructor
@Validated
public class TillController {
  private final TillService tills;
  private final com.mogada.pos.common.service.CommandService commands;

  @GetMapping("/registers")
  List<RegisterView> registers() {
    return tills.registers();
  }

  @PostMapping("/registers")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  RegisterView register(
      @Valid @RequestBody RegisterInput input,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @AuthenticationPrincipal Actor actor) {
    return commands.once(
        "register-create:" + actor.id(),
        key,
        input,
        RegisterView.class,
        () -> tills.register(input, actor));
  }

  @GetMapping("/current")
  TillView current(@AuthenticationPrincipal Actor actor) {
    return tills.current(actor);
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER','AUDITOR')")
  PageResult<TillView> history(@RequestParam(defaultValue = "0") @Min(0) int page) {
    return tills.history(page);
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
  TillView open(
      @Valid @RequestBody OpenInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return tills.open(input, key, actor);
  }

  @GetMapping("/{id}/movements")
  List<CashView> movements(@PathVariable UUID id, @AuthenticationPrincipal Actor actor) {
    return tills.movements(id, actor);
  }

  @PostMapping("/{id}/cash")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  TillView cash(
      @PathVariable UUID id,
      @Valid @RequestBody CashInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return tills.cash(id, input, key, actor);
  }

  @PostMapping("/{id}/close")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
  TillView close(
      @PathVariable UUID id,
      @Valid @RequestBody CloseInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return tills.close(id, input, key, actor);
  }
}
