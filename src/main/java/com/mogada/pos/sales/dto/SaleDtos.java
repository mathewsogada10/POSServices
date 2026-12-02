package com.mogada.pos.sales.dto;

import com.mogada.pos.sales.model.Payment.Method;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public final class SaleDtos {
  private SaleDtos() {}

  public record LineInput(
      @NotNull UUID productId,
      @NotNull @DecimalMin("0.001") @Digits(integer = 6, fraction = 3) BigDecimal quantity,
      @NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 2) BigDecimal discount) {}

  public record QuoteInput(@NotEmpty @Size(max = 100) List<@Valid LineInput> lines) {}

  public record TenderInput(
      @NotNull Method method,
      @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
      @Size(max = 100) String externalReference,
      boolean confirmed) {}

  public record CheckoutInput(
      @NotNull UUID tillId,
      @NotEmpty @Size(max = 100) List<@Valid LineInput> lines,
      @NotEmpty @Size(max = 3) List<@Valid TenderInput> payments,
      @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal expectedTotal,
      @NotNull @Size(max = 500) String discountReason) {}

  public record QuoteLine(
      UUID productId,
      String name,
      String sku,
      String unit,
      BigDecimal quantity,
      BigDecimal unitPrice,
      BigDecimal taxRate,
      BigDecimal discount,
      BigDecimal net,
      BigDecimal tax,
      BigDecimal total) {}

  public record Quote(
      List<QuoteLine> lines,
      BigDecimal subtotal,
      BigDecimal discount,
      BigDecimal net,
      BigDecimal tax,
      BigDecimal total) {}

  public record PaymentView(
      UUID id,
      String method,
      BigDecimal amount,
      String externalReference,
      String status,
      boolean refund,
      String reference,
      Instant createdAt,
      String reconciledBy,
      String reconciliationNote) {}

  public record LineView(
      UUID id,
      UUID productId,
      String name,
      String sku,
      String unit,
      BigDecimal quantity,
      BigDecimal unitPrice,
      BigDecimal discount,
      BigDecimal net,
      BigDecimal tax,
      BigDecimal cost,
      BigDecimal returnedQuantity) {}

  public record SaleView(
      UUID id,
      String reference,
      String storeName,
      String currency,
      String cashier,
      String register,
      Instant createdAt,
      BigDecimal net,
      BigDecimal discount,
      BigDecimal tax,
      BigDecimal total,
      BigDecimal cost,
      BigDecimal changeAmount,
      List<LineView> lines,
      List<PaymentView> payments) {}

  public record ReturnLineInput(
      @NotNull UUID saleLineId,
      @NotNull @DecimalMin("0.001") @Digits(integer = 6, fraction = 3) BigDecimal quantity,
      boolean restock) {}

  public record ReturnQuoteInput(@NotEmpty @Size(max = 100) List<@Valid ReturnLineInput> lines) {}

  public record AvailableTender(String method, BigDecimal amount) {}

  public record ReturnQuote(
      BigDecimal net, BigDecimal tax, BigDecimal total, List<AvailableTender> availablePayments) {}

  public record ReturnInput(
      @NotNull UUID tillId,
      @NotBlank @Size(max = 500) String reason,
      @NotEmpty @Size(max = 100) List<@Valid ReturnLineInput> lines,
      @NotEmpty @Size(max = 3) List<@Valid TenderInput> payments) {}

  public record ReturnView(
      UUID id,
      UUID saleId,
      String reference,
      String reason,
      BigDecimal net,
      BigDecimal tax,
      BigDecimal total,
      Instant createdAt) {}

  public record ReconcileInput(@NotBlank @Size(max = 500) String note) {}
}
