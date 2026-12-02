package com.mogada.pos.reporting.repository;

import com.mogada.pos.reporting.dto.ReportDtos.*;
import java.math.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ReportRepository {
  private final JdbcTemplate jdbc;

  public Map<String, Object> sales(Timestamp start, Timestamp end) {
    return jdbc.queryForMap(
        "select coalesce(sum(net),0) net, coalesce(sum(discount),0) discounts, coalesce(sum(tax),0) tax, coalesce(sum(cost),0) cost, count(*) count from sale where created_at >= ? and created_at < ?",
        start,
        end);
  }

  public Map<String, Object> returns(Timestamp start, Timestamp end) {
    return jdbc.queryForMap(
        "select coalesce(sum(net),0) net, coalesce(sum(tax),0) tax, coalesce(sum(cost),0) cost, count(*) count from sale_return where created_at >= ? and created_at < ?",
        start,
        end);
  }

  public BigDecimal inventory(Timestamp end) {
    return jdbc.queryForObject(
        "select coalesce(sum(value_change),0) from stock_movement where created_at < ?",
        BigDecimal.class,
        end);
  }

  public BigDecimal losses(Timestamp start, Timestamp end) {
    return jdbc.queryForObject(
        "select coalesce(sum(loss_value),0) from stock_movement where created_at >= ? and created_at < ?",
        BigDecimal.class,
        start,
        end);
  }

  public long lowStock() {
    return jdbc.queryForObject(
        "select count(*) from product where active and quantity <= reorder_level", Long.class);
  }

  public long unreconciled() {
    return jdbc.queryForObject(
        "select count(*) from payment where status='RECORDED_EXTERNAL'", Long.class);
  }

  public List<ProductProfit> products(Timestamp start, Timestamp end) {
    return jdbc.query(
        """
            select p.id,p.sku,p.name,sum(x.quantity) quantity,sum(x.net) net,sum(x.cost) cost
            from (
              select l.product_id,l.quantity,l.net,l.cost from sale_line l join sale s on s.id=l.sale_id where s.created_at >= ? and s.created_at < ?
              union all
              select l.product_id,-r.quantity,-r.net,-r.cost from return_line r join sale_line l on l.id=r.original_line_id join sale_return h on h.id=r.sale_return_id where h.created_at >= ? and h.created_at < ?
            ) x join product p on p.id=x.product_id group by p.id,p.sku,p.name order by sum(x.net)-sum(x.cost) desc,p.sku
            """,
        (r, i) -> {
          BigDecimal net = r.getBigDecimal("net"), cost = r.getBigDecimal("cost");
          return new ProductProfit(
              r.getObject("id", UUID.class),
              r.getString("sku"),
              r.getString("name"),
              r.getBigDecimal("quantity"),
              net,
              cost,
              net.subtract(cost),
              margin(net, cost));
        },
        start,
        end,
        start,
        end);
  }

  public List<DailySales> daily(Timestamp start, Timestamp end, String zone) {
    return jdbc.query(
        """
            select (created_at at time zone ?)::date as business_date,sum(net) net,sum(cost) cost,sum(tax) tax from (
              select created_at,net,cost,tax from sale where created_at >= ? and created_at < ?
              union all select created_at,-net,-cost,-tax from sale_return where created_at >= ? and created_at < ?
            ) x group by business_date order by business_date
            """,
        (r, i) ->
            new DailySales(
                r.getObject("business_date", LocalDate.class),
                r.getBigDecimal("net"),
                r.getBigDecimal("cost"),
                r.getBigDecimal("net").subtract(r.getBigDecimal("cost")),
                r.getBigDecimal("tax")),
        zone,
        start,
        end,
        start,
        end);
  }

  public List<TenderTotal> tenders(Timestamp start, Timestamp end) {
    return jdbc.query(
        """
            select method,coalesce(sum(amount) filter(where sale_id is not null),0) sales,coalesce(sum(amount) filter(where sale_return_id is not null),0) refunds
            from payment where created_at >= ? and created_at < ? group by method order by method
            """,
        (r, i) ->
            new TenderTotal(
                r.getString("method"),
                r.getBigDecimal("sales"),
                r.getBigDecimal("refunds"),
                r.getBigDecimal("sales").subtract(r.getBigDecimal("refunds"))),
        start,
        end);
  }

  public List<Valuation> valuation(Timestamp end) {
    return jdbc.query(
        "select p.id,p.sku,p.name,coalesce(sum(m.quantity),0) quantity,coalesce(sum(m.value_change),0) value from product p left join stock_movement m on m.product_id=p.id and m.created_at < ? group by p.id,p.sku,p.name order by p.name",
        (r, i) ->
            new Valuation(
                r.getObject("id", UUID.class),
                r.getString("sku"),
                r.getString("name"),
                r.getBigDecimal("quantity"),
                r.getBigDecimal("value")),
        end);
  }

  public static BigDecimal margin(BigDecimal net, BigDecimal cost) {
    return net.signum() <= 0
        ? null
        : net.subtract(cost).multiply(BigDecimal.valueOf(100)).divide(net, 2, RoundingMode.HALF_UP);
  }
}
