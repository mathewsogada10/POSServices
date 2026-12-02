package com.mogada.pos.reporting.dto;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class ReportDtos {
  private ReportDtos() {}

  public record Summary(
      LocalDate from,
      LocalDate to,
      String timeZone,
      String currency,
      Instant generatedAt,
      BigDecimal grossSales,
      BigDecimal discounts,
      BigDecimal returns,
      BigDecimal netSales,
      BigDecimal tax,
      BigDecimal cogs,
      BigDecimal grossProfit,
      BigDecimal margin,
      long salesCount,
      long returnsCount,
      BigDecimal inventoryValue,
      BigDecimal stockLosses,
      long lowStockCount,
      long unreconciledPayments) {}

  public record ProductProfit(
      UUID productId,
      String sku,
      String name,
      BigDecimal quantity,
      BigDecimal netSales,
      BigDecimal cogs,
      BigDecimal grossProfit,
      BigDecimal margin) {}

  public record DailySales(
      LocalDate date,
      BigDecimal netSales,
      BigDecimal cogs,
      BigDecimal grossProfit,
      BigDecimal tax) {}

  public enum Interval {
    WEEK,
    MONTH
  }

  public record TrendBucket(
      LocalDate from,
      LocalDate to,
      BigDecimal netSales,
      BigDecimal cogs,
      BigDecimal grossProfit,
      BigDecimal tax) {}

  public record TenderTotal(String method, BigDecimal sales, BigDecimal refunds, BigDecimal net) {}

  public record Valuation(
      UUID productId, String sku, String name, BigDecimal quantity, BigDecimal value) {}
}
