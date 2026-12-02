package com.mogada.pos.reporting.controller;

import com.mogada.pos.audit.model.AuditEvent;
import com.mogada.pos.audit.repository.AuditRepository;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.reporting.dto.ReportDtos.*;
import com.mogada.pos.reporting.service.ReportService;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','AUDITOR')")
public class ReportController {
  private final ReportService reports;
  private final AuditRepository audit;

  @GetMapping("/summary")
  Summary summary(@RequestParam LocalDate from, @RequestParam LocalDate to) {
    return reports.summary(from, to);
  }

  @GetMapping("/products")
  List<ProductProfit> products(@RequestParam LocalDate from, @RequestParam LocalDate to) {
    return reports.products(from, to);
  }

  @GetMapping("/daily")
  List<DailySales> daily(@RequestParam LocalDate from, @RequestParam LocalDate to) {
    return reports.daily(from, to);
  }

  @GetMapping("/tenders")
  List<TenderTotal> tenders(@RequestParam LocalDate from, @RequestParam LocalDate to) {
    return reports.tenders(from, to);
  }

  @GetMapping("/trends")
  List<TrendBucket> trends(
      @RequestParam LocalDate from,
      @RequestParam LocalDate to,
      @RequestParam(defaultValue = "WEEK") Interval interval) {
    return reports.trends(from, to, interval);
  }

  @GetMapping("/valuation")
  List<Valuation> valuation(@RequestParam LocalDate to) {
    return reports.valuation(to);
  }

  @GetMapping("/profit.csv")
  ResponseEntity<String> csv(@RequestParam LocalDate from, @RequestParam LocalDate to) {
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=product-profit.csv")
        .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
        .body(reports.profitCsv(from, to));
  }

  @GetMapping("/audit")
  PageResult<AuditEvent> audit(@RequestParam(defaultValue = "0") @Min(0) int page) {
    return PageResult.of(
        audit.findAll(PageRequest.of(page, 25, Sort.by(Sort.Direction.DESC, "createdAt"))));
  }
}
