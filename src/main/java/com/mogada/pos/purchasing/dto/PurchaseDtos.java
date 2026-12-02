package com.mogada.pos.purchasing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class PurchaseDtos {
  private PurchaseDtos() {}

  public record SupplierInput(
      @NotBlank @Size(max = 100) String name, @NotNull @Size(max = 150) String contact) {}

  public record SupplierView(UUID id, String name, String contact) {}

  public record LineInput(
      @NotNull UUID productId,
      @NotNull @DecimalMin("0.001") @Digits(integer = 6, fraction = 3) BigDecimal quantity,
      @NotNull @DecimalMin("0.000001") @Digits(integer = 9, fraction = 6) BigDecimal unitCost) {}

  public record OrderInput(
      @NotBlank @Size(max = 50) String reference,
      @NotNull UUID supplierId,
      LocalDate expectedDate,
      @NotNull @Size(max = 500) String notes,
      @NotEmpty @Size(max = 100) List<@Valid LineInput> lines) {}

  public record LineView(
      UUID id,
      UUID productId,
      String name,
      String sku,
      BigDecimal quantity,
      BigDecimal received,
      BigDecimal unitCost) {}

  public record OrderView(
      UUID id,
      String reference,
      UUID supplierId,
      String supplier,
      LocalDate expectedDate,
      String status,
      String notes,
      Instant createdAt,
      List<LineView> lines) {}
}
