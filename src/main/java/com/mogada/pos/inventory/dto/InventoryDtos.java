package com.mogada.pos.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public final class InventoryDtos {
  private InventoryDtos() {}

  public record ReceiptLine(
      @NotNull UUID productId,
      @NotNull @DecimalMin("0.001") @Digits(integer = 6, fraction = 3) BigDecimal quantity,
      @NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 6) BigDecimal unitCost) {}

  public record ReceiptInput(
      @NotBlank @Size(max = 80) String reference,
      UUID supplierId,
      UUID purchaseOrderId,
      @NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 2) BigDecimal landedCost,
      @NotNull @Size(max = 500) String notes,
      @NotEmpty @Size(max = 100) List<@Valid ReceiptLine> lines) {}

  public record ReceiptView(UUID id, String reference, BigDecimal totalCost, int lines) {}

  public record MovementView(
      UUID id,
      UUID productId,
      String name,
      String sku,
      String type,
      String reference,
      String notes,
      String actor,
      BigDecimal quantity,
      BigDecimal valueChange,
      BigDecimal lossValue,
      BigDecimal balanceAfter,
      Instant createdAt) {}

  public record AdjustmentInput(
      @NotNull UUID productId,
      @NotNull @DecimalMin("0.001") @Digits(integer = 6, fraction = 3) BigDecimal quantity,
      @Pattern(regexp = "DAMAGE|LOSS|INTERNAL_USE") @NotNull String type,
      @NotBlank @Size(max = 500) String reason) {}

  public record CountLineInput(
      @NotNull UUID productId,
      @NotNull @DecimalMin("0") @Digits(integer = 6, fraction = 3) BigDecimal counted,
      @NotNull Long version) {}

  public record CountInput(
      @NotBlank @Size(max = 100) String reference,
      @NotBlank @Size(max = 500) String reason,
      @NotEmpty @Size(max = 100) List<@Valid CountLineInput> lines) {}

  public record CountLineView(
      UUID productId, String name, BigDecimal expected, BigDecimal counted) {}

  public record CountView(
      UUID id,
      String reference,
      String reason,
      String countedBy,
      String approvedBy,
      Instant createdAt,
      Instant approvedAt,
      List<CountLineView> lines) {}
}
