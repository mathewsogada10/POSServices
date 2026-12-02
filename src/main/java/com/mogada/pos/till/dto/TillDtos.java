package com.mogada.pos.till.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class TillDtos {
  private TillDtos() {}

  public record RegisterInput(@NotBlank @Size(max = 80) String name) {}

  public record RegisterView(UUID id, String name) {}

  public record OpenInput(
      @NotNull UUID registerId,
      @NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 2) BigDecimal openingCash) {}

  public record CloseInput(
      @NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 2) BigDecimal countedCash,
      @NotNull @Size(max = 500) String reason) {}

  public record CashInput(
      @Pattern(regexp = "PAID_IN|PAID_OUT|SAFE_DROP") @NotNull String type,
      @NotNull @DecimalMin("0.01") @Digits(integer = 9, fraction = 2) BigDecimal amount,
      @NotBlank @Size(max = 500) String reason) {}

  public record TillView(
      UUID id,
      UUID registerId,
      String register,
      String cashier,
      BigDecimal openingCash,
      BigDecimal expectedCash,
      BigDecimal countedCash,
      BigDecimal variance,
      String closeReason,
      Instant openedAt,
      Instant closedAt,
      String closedBy) {}

  public record CashView(
      UUID id, String type, BigDecimal amount, String reason, String actor, Instant createdAt) {}
}
