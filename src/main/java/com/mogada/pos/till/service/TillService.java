package com.mogada.pos.till.service;

import com.mogada.pos.audit.service.AuditService;
import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.common.service.CommandService;
import com.mogada.pos.common.util.Amounts;
import com.mogada.pos.till.dto.TillDtos.*;
import com.mogada.pos.till.model.*;
import com.mogada.pos.till.repository.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class TillService {
  private final TillRepository tills;
  private final RegisterRepository registers;
  private final CashMovementRepository movements;
  private final CommandService commands;
  private final AuditService audit;

  @Transactional(readOnly = true)
  public List<RegisterView> registers() {
    return registers.findAllByOrderByNameAsc().stream()
        .map(r -> new RegisterView(r.getId(), r.getName()))
        .toList();
  }

  @Transactional
  public RegisterView register(RegisterInput input, Actor actor) {
    var r = new Register();
    r.setName(input.name().strip());
    registers.saveAndFlush(r);
    audit.record(actor.username(), "REGISTER_CREATED", r.getId(), r.getName());
    return new RegisterView(r.getId(), r.getName());
  }

  @Transactional(readOnly = true)
  public TillView current(Actor actor) {
    return tills.findByUserIdAndClosedAtIsNull(actor.id()).map(TillService::view).orElse(null);
  }

  @Transactional(readOnly = true)
  public PageResult<TillView> history(int page) {
    return PageResult.of(
        tills.findAllByOrderByCreatedAtDesc(PageRequest.of(page, 25)).map(TillService::view));
  }

  @Transactional(readOnly = true)
  public List<CashView> movements(UUID id, Actor actor) {
    var s = tills.findById(id).orElseThrow(() -> BusinessException.missing("Till"));
    authorize(s, actor);
    return movements.findBySessionIdOrderByCreatedAtDesc(id).stream()
        .map(
            m ->
                new CashView(
                    m.getId(),
                    m.getType(),
                    m.getAmount(),
                    m.getReason(),
                    m.getActor(),
                    m.getCreatedAt()))
        .toList();
  }

  public TillView open(OpenInput input, String key, Actor actor) {
    return commands.once(
        "till-open:" + actor.id(),
        key,
        input,
        TillView.class,
        () -> {
          var register =
              registers
                  .lockById(input.registerId())
                  .orElseThrow(() -> BusinessException.missing("Register"));
          Amounts.require(
              !tills.existsByRegisterIdAndClosedAtIsNull(input.registerId()),
              "This register already has an open till.");
          Amounts.require(
              tills.findByUserIdAndClosedAtIsNull(actor.id()).isEmpty(),
              "Close your existing till first.");
          var s = new TillSession();
          s.setRegister(register);
          s.setUserId(actor.id());
          s.setCashier(actor.username());
          s.setOpeningCash(input.openingCash());
          s.setExpectedCash(input.openingCash());
          tills.saveAndFlush(s);
          audit.record(actor.username(), "TILL_OPENED", s.getId(), "Float=" + input.openingCash());
          return view(s);
        });
  }

  public TillView cash(UUID id, CashInput input, String key, Actor actor) {
    return commands.once(
        "till-cash:" + actor.id(),
        key,
        Map.of("id", id, "input", input),
        TillView.class,
        () -> {
          var s = lockOpen(id, actor, true);
          BigDecimal delta =
              input.type().equals("PAID_IN") ? input.amount() : input.amount().negate();
          Amounts.require(
              s.getExpectedCash().add(delta).signum() >= 0,
              "This movement exceeds the expected cash in the drawer.");
          s.setExpectedCash(s.getExpectedCash().add(delta));
          var m = new CashMovement();
          m.setSession(s);
          m.setType(input.type());
          m.setAmount(input.amount());
          m.setReason(input.reason().strip());
          m.setActor(actor.username());
          movements.save(m);
          audit.record(
              actor.username(),
              "CASH_MOVEMENT",
              s.getId(),
              input.type() + ": " + input.amount() + "; " + input.reason());
          return view(s);
        });
  }

  public TillView close(UUID id, CloseInput input, String key, Actor actor) {
    return commands.once(
        "till-close:" + actor.id(),
        key,
        Map.of("id", id, "input", input),
        TillView.class,
        () -> {
          var s = lockOpen(id, actor, true);
          Amounts.require(
              input.countedCash().compareTo(s.getExpectedCash()) == 0 || !input.reason().isBlank(),
              "Explain the closing cash variance.");
          s.setCountedCash(input.countedCash());
          s.setCloseReason(input.reason().strip());
          s.setClosedAt(Instant.now());
          s.setClosedBy(actor.username());
          audit.record(
              actor.username(),
              "TILL_CLOSED",
              id,
              "Expected="
                  + s.getExpectedCash()
                  + ", counted="
                  + input.countedCash()
                  + "; "
                  + input.reason());
          return view(s);
        });
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public TillSession lockOpen(UUID id, Actor actor, boolean allowManager) {
    var s = tills.lockById(id).orElseThrow(() -> BusinessException.missing("Till"));
    if (!s.getUserId().equals(actor.id()) && !(allowManager && actor.role().canManage()))
      throw BusinessException.forbidden("Use your own till session.");
    Amounts.require(s.getClosedAt() == null, "This till is closed. Open a till before proceeding.");
    return s;
  }

  private void authorize(TillSession s, Actor actor) {
    if (!s.getUserId().equals(actor.id()) && !actor.role().canReport())
      throw BusinessException.forbidden("This till belongs to another user.");
  }

  public static TillView view(TillSession s) {
    return new TillView(
        s.getId(),
        s.getRegister().getId(),
        s.getRegister().getName(),
        s.getCashier(),
        s.getOpeningCash(),
        s.getExpectedCash(),
        s.getCountedCash(),
        s.getCountedCash() == null ? null : s.getCountedCash().subtract(s.getExpectedCash()),
        s.getCloseReason(),
        s.getCreatedAt(),
        s.getClosedAt(),
        s.getClosedBy());
  }
}
