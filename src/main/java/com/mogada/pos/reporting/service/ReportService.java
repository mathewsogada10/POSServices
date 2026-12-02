package com.mogada.pos.reporting.service;

import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.config.PosProperties;
import com.mogada.pos.reporting.dto.ReportDtos.*;
import com.mogada.pos.reporting.repository.ReportRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ReportService {
  private final ReportRepository reports;
  private final PosProperties properties;

  private record Period(Timestamp start, Timestamp end) {}

  private Period period(LocalDate from, LocalDate to) {
    if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 365)
      throw BusinessException.invalid("Choose an inclusive date range of at most 366 days.");
    return new Period(
        Timestamp.from(from.atStartOfDay(properties.zoneId()).toInstant()),
        Timestamp.from(to.plusDays(1).atStartOfDay(properties.zoneId()).toInstant()));
  }

  public Summary summary(LocalDate from, LocalDate to) {
    var p = period(from, to);
    var s = reports.sales(p.start(), p.end());
    var r = reports.returns(p.start(), p.end());
    BigDecimal net = amount(s, "net").subtract(amount(r, "net")),
        cost = amount(s, "cost").subtract(amount(r, "cost"));
    return new Summary(
        from,
        to,
        properties.getZone(),
        properties.getCurrency(),
        Instant.now(),
        amount(s, "net").add(amount(s, "discounts")),
        amount(s, "discounts"),
        amount(r, "net"),
        net,
        amount(s, "tax").subtract(amount(r, "tax")),
        cost,
        net.subtract(cost),
        ReportRepository.margin(net, cost),
        ((Number) s.get("count")).longValue(),
        ((Number) r.get("count")).longValue(),
        reports.inventory(p.end()),
        reports.losses(p.start(), p.end()),
        reports.lowStock(),
        reports.unreconciled());
  }

  public List<ProductProfit> products(LocalDate from, LocalDate to) {
    var p = period(from, to);
    return reports.products(p.start(), p.end());
  }

  public List<DailySales> daily(LocalDate from, LocalDate to) {
    var p = period(from, to);
    var actual =
        reports.daily(p.start(), p.end(), properties.getZone()).stream()
            .collect(Collectors.toMap(DailySales::date, x -> x));
    return from.datesUntil(to.plusDays(1))
        .map(
            d ->
                actual.getOrDefault(
                    d,
                    new DailySales(
                        d, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)))
        .toList();
  }

  public List<TrendBucket> trends(LocalDate from, LocalDate to, Interval interval) {
    var days = daily(from, to);
    var buckets = new ArrayList<TrendBucket>();
    int index = 0;
    for (LocalDate start = from; !start.isAfter(to); ) {
      LocalDate end =
          interval == Interval.WEEK
              ? start.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
              : start.with(TemporalAdjusters.lastDayOfMonth());
      if (end.isAfter(to)) end = to;
      BigDecimal net = BigDecimal.ZERO, cost = BigDecimal.ZERO, tax = BigDecimal.ZERO;
      while (index < days.size() && !days.get(index).date().isAfter(end)) {
        var day = days.get(index++);
        net = net.add(day.netSales());
        cost = cost.add(day.cogs());
        tax = tax.add(day.tax());
      }
      buckets.add(new TrendBucket(start, end, net, cost, net.subtract(cost), tax));
      start = end.plusDays(1);
    }
    return List.copyOf(buckets);
  }

  public List<TenderTotal> tenders(LocalDate from, LocalDate to) {
    var p = period(from, to);
    return reports.tenders(p.start(), p.end());
  }

  public List<Valuation> valuation(LocalDate to) {
    return reports.valuation(
        Timestamp.from(to.plusDays(1).atStartOfDay(properties.zoneId()).toInstant()));
  }

  public String profitCsv(LocalDate from, LocalDate to) {
    var b =
        new StringBuilder(
            "SKU,Product,Net quantity,Net sales,COGS,Gross profit,Margin percent\r\n");
    products(from, to)
        .forEach(
            p ->
                b.append(csv(p.sku()))
                    .append(',')
                    .append(csv(p.name()))
                    .append(',')
                    .append(p.quantity())
                    .append(',')
                    .append(p.netSales())
                    .append(',')
                    .append(p.cogs())
                    .append(',')
                    .append(p.grossProfit())
                    .append(',')
                    .append(p.margin() == null ? "" : p.margin())
                    .append("\r\n"));
    return b.toString();
  }

  private String csv(String input) {
    String value = input.matches("(?s)^[\\s]*[=+@-].*") ? "'" + input : input;
    return "\"" + value.replace("\"", "\"\"") + "\"";
  }

  private BigDecimal amount(Map<String, Object> row, String key) {
    return (BigDecimal) row.get(key);
  }
}
