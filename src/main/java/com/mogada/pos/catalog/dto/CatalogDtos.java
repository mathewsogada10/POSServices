package com.mogada.pos.catalog.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;

public final class CatalogDtos {
  private CatalogDtos() {}

  public record ImportInput(@NotEmpty @Size(max = 500) List<@Valid ProductInput> products) {}

  public record ImportResult(int imported) {}

  public record ProductInput(
      @NotBlank @Size(max = 50) String sku,
      @NotBlank @Size(max = 150) String name,
      @NotBlank @Size(max = 80) String category,
      @NotBlank @Size(max = 20) String unit,
      @NotNull @Size(max = 20) Set<@NotBlank @Size(max = 80) String> barcodes,
      @NotNull @DecimalMin("0.01") @Digits(integer = 9, fraction = 2) BigDecimal sellingPrice,
      @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
          BigDecimal taxRate,
      @NotNull @DecimalMin("0") @Digits(integer = 6, fraction = 3) BigDecimal reorderLevel,
      boolean active,
      Long version) {}

  public record ProductView(
      UUID id,
      long version,
      String sku,
      String name,
      String category,
      String unit,
      Set<String> barcodes,
      BigDecimal sellingPrice,
      BigDecimal taxRate,
      BigDecimal quantity,
      BigDecimal averageCost,
      BigDecimal inventoryValue,
      BigDecimal reorderLevel,
      boolean active) {}
}
