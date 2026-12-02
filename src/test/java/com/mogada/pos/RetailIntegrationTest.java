package com.mogada.pos;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mogada.pos.auth.dto.*;
import com.mogada.pos.auth.dto.AuthDtos.CreateUser;
import com.mogada.pos.auth.model.Role;
import com.mogada.pos.auth.repository.UserRepository;
import com.mogada.pos.auth.service.AuthService;
import com.mogada.pos.catalog.dto.CatalogDtos.*;
import com.mogada.pos.catalog.repository.ProductRepository;
import com.mogada.pos.catalog.service.CatalogService;
import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.inventory.dto.InventoryDtos.*;
import com.mogada.pos.inventory.service.InventoryService;
import com.mogada.pos.purchasing.service.PurchaseService;
import com.mogada.pos.reporting.dto.ReportDtos.Interval;
import com.mogada.pos.reporting.service.ReportService;
import com.mogada.pos.sales.dto.SaleDtos.*;
import com.mogada.pos.sales.model.Payment.Method;
import com.mogada.pos.sales.service.SaleService;
import com.mogada.pos.till.dto.TillDtos.*;
import com.mogada.pos.till.service.TillService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RetailIntegrationTest {
  @Container
  static final PostgreSQLContainer<?> DATABASE = new PostgreSQLContainer<>("postgres:17-alpine");

  static final String BOOTSTRAP_PASSWORD = UUID.randomUUID().toString();

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry r) {
    r.add("spring.datasource.url", DATABASE::getJdbcUrl);
    r.add("spring.datasource.username", DATABASE::getUsername);
    r.add("spring.datasource.password", DATABASE::getPassword);
    r.add("pos.admin-password", () -> BOOTSTRAP_PASSWORD);
    r.add("pos.demo-data", () -> false);
  }

  @Autowired CatalogService catalog;
  @Autowired InventoryService inventory;
  @Autowired SaleService sales;
  @Autowired TillService tills;
  @Autowired AuthService auth;
  @Autowired UserRepository users;
  @Autowired ProductRepository products;
  @Autowired ReportService reports;
  @Autowired PurchaseService purchasing;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  Actor actor;
  TillView till;

  static BigDecimal n(String value) {
    return new BigDecimal(value);
  }

  static String key() {
    return UUID.randomUUID().toString();
  }

  @BeforeEach
  void setup() {
    Actor owner = AuthService.actor(users.findByUsername("admin").orElseThrow());
    var u =
        auth.createUser(
            new CreateUser(
                "u" + key().replace("-", ""),
                "Test operator",
                Role.ADMIN,
                UUID.randomUUID().toString()),
            owner);
    actor = new Actor(u.id(), u.username(), u.displayName(), u.role());
    var register = tills.register(new RegisterInput("Counter " + key()), actor);
    till = tills.open(new OpenInput(register.id(), n("1000")), key(), actor);
  }

  ProductView product(String price) {
    return catalog.save(
        null,
        new ProductInput(
            "T-" + key(),
            "Test " + key(),
            "Testing",
            "each",
            Set.of("00" + key()),
            n(price),
            n("0"),
            n("2"),
            true,
            null),
        actor);
  }

  void receive(UUID id, String qty, String cost) {
    inventory.receive(
        new ReceiptInput(
            "R-" + key(),
            null,
            null,
            n("0"),
            "Test receiving",
            List.of(new ReceiptLine(id, n(qty), n(cost)))),
        key(),
        actor);
  }

  SaleView sale(UUID id, String qty, String discount, String total) {
    return sales.checkout(checkout(id, qty, discount, total, till.id()), key(), actor);
  }

  CheckoutInput checkout(UUID id, String qty, String discount, String total, UUID tillId) {
    return new CheckoutInput(
        tillId,
        List.of(new LineInput(id, n(qty), n(discount))),
        List.of(new TenderInput(Method.CASH, n(total), null, true)),
        n(total),
        "Approved test discount");
  }

  @Test
  void historicalCostAndOriginalCostReturnSurviveRestock() {
    var p = product("180");
    receive(p.id(), "10", "100");
    receive(p.id(), "10", "140");
    var sale = sale(p.id(), "6", "60", "1020");
    assertThat(sale.cost()).isEqualByComparingTo("720");
    receive(p.id(), "20", "200");
    assertThat(sales.get(sale.id(), actor).cost()).isEqualByComparingTo("720");
    var ret =
        sales.refund(
            sale.id(),
            new ReturnInput(
                till.id(),
                "Customer return",
                List.of(new ReturnLineInput(sale.lines().getFirst().id(), n("1"), true)),
                List.of(new TenderInput(Method.CASH, n("170"), null, true))),
            key(),
            actor);
    assertThat(ret.total()).isEqualByComparingTo("170");
    var actual = products.findById(p.id()).orElseThrow();
    assertThat(actual.getQuantity()).isEqualByComparingTo("35");
    assertThat(actual.getInventoryValue()).isEqualByComparingTo("5800");
    assertThat(
            jdbc.queryForObject(
                "select cost from sale_return where id=?", BigDecimal.class, ret.id()))
        .isEqualByComparingTo("120");
  }

  @Test
  void duplicateCheckoutPostsOnceAndMismatchedReuseFails() {
    var p = product("100");
    receive(p.id(), "5", "60");
    String key = key();
    var request = checkout(p.id(), "1", "0", "100", till.id());
    var first = sales.checkout(request, key, actor);
    var second = sales.checkout(request, key, actor);
    assertThat(second.id()).isEqualTo(first.id());
    assertThat(products.findById(p.id()).orElseThrow().getQuantity()).isEqualByComparingTo("4");
    assertThatThrownBy(
            () -> sales.checkout(checkout(p.id(), "2", "0", "200", till.id()), key, actor))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("different content");
  }

  @Test
  void concurrentTillsCannotSellTheSameLastUnit() throws Exception {
    var p = product("100");
    receive(p.id(), "1", "60");
    var otherUser =
        auth.createUser(
            new CreateUser(
                "v" + key().replace("-", ""),
                "Second operator",
                Role.ADMIN,
                UUID.randomUUID().toString()),
            actor);
    Actor other =
        new Actor(otherUser.id(), otherUser.username(), otherUser.displayName(), otherUser.role());
    var register = tills.register(new RegisterInput("Counter " + key()), actor);
    var otherTill = tills.open(new OpenInput(register.id(), n("0")), key(), other);
    try (var pool = Executors.newFixedThreadPool(2)) {
      Callable<Boolean> a = () -> attempt(checkout(p.id(), "1", "0", "100", till.id()), actor);
      Callable<Boolean> b = () -> attempt(checkout(p.id(), "1", "0", "100", otherTill.id()), other);
      var results = pool.invokeAll(List.of(a, b));
      assertThat(
              results.stream()
                  .filter(
                      f -> {
                        try {
                          return f.get();
                        } catch (Exception e) {
                          throw new AssertionError(e);
                        }
                      })
                  .count())
          .isEqualTo(1);
    }
    assertThat(products.findById(p.id()).orElseThrow().getQuantity()).isZero();
  }

  boolean attempt(CheckoutInput request, Actor user) {
    try {
      sales.checkout(request, key(), user);
      return true;
    } catch (BusinessException e) {
      return false;
    }
  }

  @Test
  void staleCountCannotOverwriteInterveningStock() {
    var p = product("100");
    receive(p.id(), "10", "60");
    p = catalog.search(p.sku(), false, false, 0, 25, actor).items().getFirst();
    UUID id = p.id();
    var count =
        inventory.count(
            new CountInput(
                "Count " + key(), "Recount", List.of(new CountLineInput(id, n("8"), p.version()))),
            key(),
            actor);
    receive(id, "1", "70");
    assertThatThrownBy(() -> inventory.approve(count.id(), key(), actor))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("Stock changed");
    assertThat(products.findById(id).orElseThrow().getQuantity()).isEqualByComparingTo("11");
  }

  @Test
  void fractionalFullReturnReversesAllRoundingResidue() {
    var p = product("1");
    receive(p.id(), "3", "0.333333");
    var sale = sale(p.id(), "3", "0.01", "2.99");
    var line = sale.lines().getFirst();
    for (String amount : List.of("1.00", "0.99", "1.00"))
      sales.refund(
          sale.id(),
          new ReturnInput(
              till.id(),
              "Partial return",
              List.of(new ReturnLineInput(line.id(), n("1"), true)),
              List.of(new TenderInput(Method.CASH, n(amount), null, true))),
          key(),
          actor);
    assertThat(products.findById(p.id()).orElseThrow().getInventoryValue())
        .isEqualByComparingTo("0.999999");
    assertThatThrownBy(
            () ->
                sales.refund(
                    sale.id(),
                    new ReturnInput(
                        till.id(),
                        "Excess",
                        List.of(new ReturnLineInput(line.id(), n("1"), true)),
                        List.of(new TenderInput(Method.CASH, n("1"), null, true))),
                    key(),
                    actor))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void cashChangeAndTillVarianceUseAppliedTenderOnly() {
    var p = product("100");
    receive(p.id(), "2", "60");
    var input =
        new CheckoutInput(
            till.id(),
            List.of(new LineInput(p.id(), n("1"), n("0"))),
            List.of(new TenderInput(Method.CASH, n("150"), null, true)),
            n("100"),
            "");
    var sale = sales.checkout(input, key(), actor);
    assertThat(sale.changeAmount()).isEqualByComparingTo("50");
    assertThat(tills.current(actor).expectedCash()).isEqualByComparingTo("1100");
    var closed = tills.close(till.id(), new CloseInput(n("1095"), "Short by five"), key(), actor);
    assertThat(closed.variance()).isEqualByComparingTo("-5");
    assertThatThrownBy(() -> sales.checkout(input, key(), actor))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("closed");
  }

  @Test
  void priceChangeRequiresARequoteAndRollsBackStock() {
    var p = product("100");
    receive(p.id(), "2", "60");
    var request = checkout(p.id(), "1", "0", "99", till.id());
    assertThatThrownBy(() -> sales.checkout(request, key(), actor))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("Prices");
    assertThat(products.findById(p.id()).orElseThrow().getQuantity()).isEqualByComparingTo("2");
  }

  @Test
  void noCostReceiptOrNegativeQuantityIsRejectedAtApi() throws Exception {
    var p = product("100");
    var authentication =
        new UsernamePasswordAuthenticationToken(
            actor, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    mvc.perform(
            post("/api/inventory/receipts")
                .with(authentication(authentication))
                .with(csrf())
                .header("Idempotency-Key", key())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"reference\":\"invalid\",\"landedCost\":0,\"notes\":\"\",\"lines\":[{\"productId\":\""
                        + p.id()
                        + "\",\"quantity\":-1,\"unitCost\":null}]}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void cashierCannotReadProfitOrSetPricesAndCostsAreRedacted() throws Exception {
    var p = product("100");
    var cashier = new Actor(actor.id(), actor.username(), actor.displayName(), Role.CASHIER);
    var a =
        new UsernamePasswordAuthenticationToken(
            cashier, null, List.of(new SimpleGrantedAuthority("ROLE_CASHIER")));
    mvc.perform(get("/api/reports/summary?from=2026-01-01&to=2026-01-01").with(authentication(a)))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/products").param("q", p.sku()).with(authentication(a)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].averageCost").isEmpty());
    var input =
        new ProductInput(
            "CASHIER-TEST",
            "Forbidden product",
            "Testing",
            "each",
            Set.of(),
            n("100"),
            n("0"),
            n("0"),
            true,
            null);
    mvc.perform(
            post("/api/products")
                .with(authentication(a))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(input)))
        .andExpect(status().isForbidden());
  }

  @Test
  void sessionCookieIsHttpOnlyAndNativeTokenIsRevokedOnLogout() throws Exception {
    String payload =
        mapper.writeValueAsString(
            Map.of("username", "admin", "password", BOOTSTRAP_PASSWORD, "android", true));
    var result =
        mvc.perform(
                post("/api/auth/login")
                    .header("X-POS-Client", "android")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(payload))
            .andExpect(status().isOk())
            .andReturn();
    String token = mapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk());
    mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
        .andExpect(status().isNoContent());
    mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload.replace("true", "false")))
        .andExpect(status().isOk())
        .andExpect(cookie().httpOnly("POS_SESSION", true))
        .andExpect(jsonPath("$.token").isEmpty());
  }

  @Test
  void productSearchMatchesInternalIdAndBarcodeWithoutWildcardExpansion() {
    var product = product("100");
    assertThat(catalog.search(product.id().toString(), false, false, 0, 25, actor).items())
        .extracting(ProductView::id)
        .containsExactly(product.id());
    assertThat(
            catalog
                .search(product.barcodes().iterator().next(), false, false, 0, 25, actor)
                .items())
        .extracting(ProductView::id)
        .containsExactly(product.id());
    assertThat(catalog.search("%_", false, false, 0, 25, actor).items()).isEmpty();
  }

  @Test
  void returnQuotePreservesOriginalCostAndRemainingTenderAfterPartialRefund() {
    var product = product("100");
    receive(product.id(), "3", "60");
    var sale = sale(product.id(), "3", "0", "300");
    var line = new ReturnLineInput(sale.lines().getFirst().id(), n("1"), true);
    var quote = sales.quoteReturn(sale.id(), new ReturnQuoteInput(List.of(line)), actor);
    assertThat(quote.total()).isEqualByComparingTo("100");
    assertThat(quote.availablePayments().getFirst().amount()).isEqualByComparingTo("300");
    sales.refund(
        sale.id(),
        new ReturnInput(
            till.id(),
            "Partial refund",
            List.of(line),
            List.of(new TenderInput(Method.CASH, n("100"), null, true))),
        key(),
        actor);
    var remaining = sales.quoteReturn(sale.id(), new ReturnQuoteInput(List.of(line)), actor);
    assertThat(remaining.availablePayments().getFirst().amount()).isEqualByComparingTo("200");
    assertThat(remaining.total()).isEqualByComparingTo("100");
  }

  @Test
  void productCreationIsIdempotentAtHttpBoundary() throws Exception {
    var input =
        new ProductInput(
            "HTTP-" + key(),
            "HTTP product",
            "Testing",
            "each",
            Set.of(),
            n("100"),
            n("0"),
            n("0"),
            true,
            null);
    var a =
        new UsernamePasswordAuthenticationToken(
            actor, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    String identity = key();
    var first =
        mvc.perform(
                post("/api/products")
                    .with(authentication(a))
                    .with(csrf())
                    .header("Idempotency-Key", identity)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(input)))
            .andExpect(status().isCreated())
            .andReturn();
    var repeated =
        mvc.perform(
                post("/api/products")
                    .with(authentication(a))
                    .with(csrf())
                    .header("Idempotency-Key", identity)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(input)))
            .andExpect(status().isCreated())
            .andReturn();
    assertThat(repeated.getResponse().getContentAsString())
        .isEqualTo(first.getResponse().getContentAsString());
  }

  @Test
  void invalidBatchImportRollsBackEveryProduct() {
    var existing = product("100");
    String sku = "IMPORT-" + key();
    var first =
        new ProductInput(
            sku,
            "Should roll back",
            "Testing",
            "each",
            Set.of(),
            n("100"),
            n("0"),
            n("0"),
            true,
            null);
    var duplicate =
        new ProductInput(
            existing.sku(),
            "Duplicate",
            "Testing",
            "each",
            Set.of(),
            n("100"),
            n("0"),
            n("0"),
            true,
            null);
    assertThatThrownBy(
            () -> catalog.importProducts(new ImportInput(List.of(first, duplicate)), key(), actor))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    assertThat(products.findBySku(sku)).isEmpty();
  }

  @Test
  void multibytePasswordCannotBypassBcryptByteLimit() {
    assertThatThrownBy(
            () ->
                auth.createUser(
                    new CreateUser(
                        "unicode" + key().replace("-", ""),
                        "Test",
                        Role.CASHIER,
                        "\u00e9".repeat(40)),
                    actor))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("72 UTF-8 bytes");
  }

  @Test
  void reportUsesBusinessTimeZoneAndCsvEscapesFormulas() {
    assertThat(reports.daily(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2))).hasSize(2);
    var p = product("100");
    receive(p.id(), "2", "60");
    var s = sale(p.id(), "1", "0", "100");
    jdbc.update(
        "update sale set created_at=? where id=?",
        java.sql.Timestamp.from(Instant.parse("2026-01-31T21:30:00Z")),
        s.id());
    assertThat(reports.products(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 1, 31)))
        .noneMatch(r -> r.productId().equals(p.id()));
    assertThat(reports.products(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 1)))
        .anyMatch(r -> r.productId().equals(p.id()) && r.grossProfit().compareTo(n("40")) == 0);
    assertThat(
            reports.daily(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 1)).getFirst().netSales())
        .isEqualByComparingTo("100");
    jdbc.update("update product set name=? where id=?", "=FORMULA\nsecond line", p.id());
    assertThat(reports.profitCsv(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 1)))
        .contains("\"'=FORMULA\nsecond line\"");
  }

  @Test
  void exactScannerLookupIsIndependentOfSearchPagesAndRejectsAmbiguousCodes() throws Exception {
    var p = product("100");
    jdbc.update(
        """
        insert into product (id,created_at,version,sku,name,category,unit,selling_price,tax_rate,quantity,inventory_value,reorder_level,active)
        select gen_random_uuid(),created_at,0,sku || '-' || item,'A ' || sku,category,unit,selling_price,tax_rate,quantity,inventory_value,reorder_level,active
        from product cross join generate_series(1,125) item where id=?
        """,
        p.id());
    assertThat(catalog.search(p.sku(), false, false, 0, 100, actor).items())
        .noneMatch(item -> item.id().equals(p.id()));
    var cashier = new Actor(actor.id(), actor.username(), actor.displayName(), Role.CASHIER);
    var authentication =
        new UsernamePasswordAuthenticationToken(
            cashier, null, List.of(new SimpleGrantedAuthority("ROLE_CASHIER")));
    mvc.perform(
            get("/api/products/lookup")
                .param("code", p.sku().toLowerCase(Locale.ROOT))
                .with(authentication(authentication)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(p.id().toString()))
        .andExpect(jsonPath("$.averageCost").isEmpty());
    assertThat(catalog.lookup(p.id().toString(), actor).id()).isEqualTo(p.id());
    String barcode = p.barcodes().iterator().next();
    assertThat(catalog.lookup(barcode, actor).id()).isEqualTo(p.id());
    catalog.save(
        null,
        new ProductInput(
            barcode,
            "Ambiguous code",
            "Test",
            "each",
            Set.of(),
            n("10"),
            n("0"),
            n("0"),
            true,
            null),
        actor);
    assertThatThrownBy(() -> catalog.lookup(barcode, actor))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("more than one");
    assertThatThrownBy(() -> catalog.lookup("missing-" + key(), actor))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("was not found");
  }

  @Test
  void supplierSearchPagesThousandRecordsAndEscapesLiteralWildcards() throws Exception {
    String prefix = "Supplier-" + key();
    jdbc.update(
        "insert into supplier(id,created_at,name,contact) select gen_random_uuid(),now(),? || '-' || lpad(item::text,4,'0'), 'Contact ' || item from generate_series(1,1000) item",
        prefix);
    var first = purchasing.suppliers(prefix, 0, 25);
    var last = purchasing.suppliers(prefix, 39, 25);
    assertThat(first.total()).isEqualTo(1000);
    assertThat(first.pages()).isEqualTo(40);
    assertThat(first.items()).hasSize(25);
    assertThat(last.items()).hasSize(25);
    assertThat(first.items()).doesNotContainAnyElementsOf(last.items());
    jdbc.update(
        "insert into supplier(id,created_at,name,contact) values (gen_random_uuid(),now(),?,?)",
        prefix + "-literal",
        "%_literal");
    assertThat(purchasing.suppliers("%_literal", 0, 10).items()).hasSize(1);
    var authentication =
        new UsernamePasswordAuthenticationToken(
            actor, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    mvc.perform(
            get("/api/purchasing/suppliers")
                .param("q", prefix)
                .param("size", "10")
                .with(authentication(authentication)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items.length()").value(10))
        .andExpect(jsonPath("$.total").value(1001));
    mvc.perform(
            get("/api/purchasing/suppliers")
                .param("size", "101")
                .with(authentication(authentication)))
        .andExpect(status().isBadRequest());
  }

  @Test
  void financialTrendsIncludeNetTaxReturnsZeroBucketsAndPartialCalendarPeriods() {
    var p = product("100");
    catalog.save(
        p.id(),
        new ProductInput(
            p.sku(),
            p.name(),
            p.category(),
            p.unit(),
            p.barcodes(),
            n("100"),
            n("16"),
            p.reorderLevel(),
            true,
            p.version()),
        actor);
    receive(p.id(), "3", "60");
    var sold = sale(p.id(), "2", "0", "232");
    var returned =
        sales.refund(
            sold.id(),
            new ReturnInput(
                till.id(),
                "Trend return",
                List.of(new ReturnLineInput(sold.lines().getFirst().id(), n("1"), true)),
                List.of(new TenderInput(Method.CASH, n("116"), null, true))),
            key(),
            actor);
    jdbc.update(
        "update sale set created_at=? where id=?",
        java.sql.Timestamp.from(Instant.parse("2028-01-31T21:30:00Z")),
        sold.id());
    jdbc.update(
        "update sale_return set created_at=? where id=?",
        java.sql.Timestamp.from(Instant.parse("2028-02-29T21:30:00Z")),
        returned.id());
    var from = LocalDate.of(2028, 1, 29);
    var to = LocalDate.of(2028, 3, 2);
    var monthly = reports.trends(from, to, Interval.MONTH);
    assertThat(monthly).hasSize(3);
    assertThat(monthly.getFirst().from()).isEqualTo(from);
    assertThat(monthly.getFirst().to()).isEqualTo(LocalDate.of(2028, 1, 31));
    assertThat(monthly.getFirst().netSales()).isEqualByComparingTo("0");
    assertThat(monthly.get(1).netSales()).isEqualByComparingTo("200");
    assertThat(monthly.get(1).cogs()).isEqualByComparingTo("120");
    assertThat(monthly.get(1).tax()).isEqualByComparingTo("32");
    assertThat(monthly.getLast().grossProfit()).isEqualByComparingTo("-40");
    assertThat(monthly.getLast().tax()).isEqualByComparingTo("-16");
    assertThat(monthly.getLast().to()).isEqualTo(to);
    var weekly = reports.trends(from, to, Interval.WEEK);
    assertThat(weekly.getFirst().to().getDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);
    assertThat(weekly).anyMatch(bucket -> bucket.netSales().signum() == 0);
    var summary = reports.summary(from, to);
    assertThat(
            weekly.stream()
                .map(bucket -> bucket.netSales())
                .reduce(BigDecimal.ZERO, BigDecimal::add))
        .isEqualByComparingTo(summary.netSales());
    assertThat(
            weekly.stream().map(bucket -> bucket.cogs()).reduce(BigDecimal.ZERO, BigDecimal::add))
        .isEqualByComparingTo(summary.cogs());
    assertThat(weekly.stream().map(bucket -> bucket.tax()).reduce(BigDecimal.ZERO, BigDecimal::add))
        .isEqualByComparingTo(summary.tax());
    assertThat(reports.trends(from, from, Interval.WEEK)).hasSize(1);
    assertThatThrownBy(() -> reports.trends(to, from, Interval.WEEK))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void administratorResetRevokesSessionsAndRequiresPasswordChangeBeforeWorkspaceAccess()
      throws Exception {
    Actor owner = AuthService.actor(users.findByUsername("admin").orElseThrow());
    String oldPassword = key();
    var user =
        auth.createUser(
            new CreateUser(
                "reset" + key().replace("-", ""), "Reset operator", Role.CASHIER, oldPassword),
            owner);
    var original = auth.login(new AuthDtos.Login(user.username(), oldPassword, true));
    var ownerSession = auth.login(new AuthDtos.Login("admin", BOOTSTRAP_PASSWORD, true));
    var resetResponse =
        mvc.perform(
                post("/api/auth/users/" + user.id() + "/password-reset")
                    .header("Authorization", "Bearer " + ownerSession.token())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        mapper.writeValueAsString(new AuthDtos.ResetPassword(BOOTSTRAP_PASSWORD))))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andReturn();
    var reset =
        mapper.readValue(
            resetResponse.getResponse().getContentAsString(), AuthDtos.PasswordReset.class);
    assertThat(reset.expiresAt()).isAfter(Instant.now().plus(Duration.ofHours(23)));
    assertThat(users.findById(user.id()).orElseThrow().getPasswordHash())
        .doesNotContain(reset.temporaryPassword());
    mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + original.token()))
        .andExpect(status().isUnauthorized());
    assertThatThrownBy(() -> auth.login(new AuthDtos.Login(user.username(), oldPassword, true)))
        .isInstanceOf(BusinessException.class);
    var temporary =
        auth.login(new AuthDtos.Login(user.username(), reset.temporaryPassword(), true));
    assertThat(temporary.user().passwordChangeRequired()).isTrue();
    mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + temporary.token()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.passwordChangeRequired").value(true));
    for (String endpoint :
        List.of("/api/settings", "/api/products", "/api/auth/users", "/v3/api-docs"))
      mvc.perform(get(endpoint).header("Authorization", "Bearer " + temporary.token()))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
    mvc.perform(
            post("/api/auth/password")
                .header("Authorization", "Bearer " + temporary.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    mapper.writeValueAsString(
                        new AuthDtos.ChangePassword(
                            reset.temporaryPassword(), reset.temporaryPassword()))))
        .andExpect(status().isUnprocessableEntity());
    String permanent = key();
    mvc.perform(
            post("/api/auth/password")
                .header("Authorization", "Bearer " + temporary.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    mapper.writeValueAsString(
                        new AuthDtos.ChangePassword(reset.temporaryPassword(), permanent))))
        .andExpect(status().isNoContent());
    mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + temporary.token()))
        .andExpect(status().isUnauthorized());
    assertThatThrownBy(
            () -> auth.login(new AuthDtos.Login(user.username(), reset.temporaryPassword(), true)))
        .isInstanceOf(BusinessException.class);
    var signedIn = auth.login(new AuthDtos.Login(user.username(), permanent, true));
    assertThat(signedIn.user().passwordChangeRequired()).isFalse();
    mvc.perform(get("/api/products").header("Authorization", "Bearer " + signedIn.token()))
        .andExpect(status().isOk());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from command_result where response like ?",
                Integer.class,
                "%" + reset.temporaryPassword() + "%"))
        .isZero();
  }

  @Test
  void resetRequiresAdministratorReauthenticationAndExpiresOrReplacesTemporaryPasswords()
      throws Exception {
    Actor owner = AuthService.actor(users.findByUsername("admin").orElseThrow());
    var target =
        auth.createUser(
            new CreateUser(
                "expiry" + key().replace("-", ""), "Expiry operator", Role.CASHIER, key()),
            owner);
    assertThatThrownBy(
            () -> auth.resetPassword(target.id(), new AuthDtos.ResetPassword("incorrect"), owner))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("incorrect");
    assertThatThrownBy(
            () ->
                auth.resetPassword(
                    owner.id(), new AuthDtos.ResetPassword(BOOTSTRAP_PASSWORD), owner))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("own account");
    var unauthorized = new Actor(actor.id(), actor.username(), actor.displayName(), Role.MANAGER);
    var authentication =
        new UsernamePasswordAuthenticationToken(
            unauthorized, null, List.of(new SimpleGrantedAuthority("ROLE_MANAGER")));
    mvc.perform(
            post("/api/auth/users/" + target.id() + "/password-reset")
                .with(authentication(authentication))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(new AuthDtos.ResetPassword(BOOTSTRAP_PASSWORD))))
        .andExpect(status().isForbidden());
    var first =
        auth.resetPassword(target.id(), new AuthDtos.ResetPassword(BOOTSTRAP_PASSWORD), owner);
    var second =
        auth.resetPassword(target.id(), new AuthDtos.ResetPassword(BOOTSTRAP_PASSWORD), owner);
    assertThatThrownBy(
            () ->
                auth.login(new AuthDtos.Login(target.username(), first.temporaryPassword(), true)))
        .isInstanceOf(BusinessException.class);
    var session =
        auth.login(new AuthDtos.Login(target.username(), second.temporaryPassword(), true));
    jdbc.update(
        "update app_user set temporary_password_expires_at=? where id=?",
        java.sql.Timestamp.from(Instant.now().minusSeconds(1)),
        target.id());
    assertThatThrownBy(
            () ->
                auth.login(new AuthDtos.Login(target.username(), second.temporaryPassword(), true)))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(
            () ->
                auth.changePassword(
                    new AuthDtos.ChangePassword(second.temporaryPassword(), key()), session.user()))
        .isInstanceOf(BusinessException.class);
    auth.setActive(target.id(), false, owner);
    assertThatThrownBy(
            () ->
                auth.resetPassword(
                    target.id(), new AuthDtos.ResetPassword(BOOTSTRAP_PASSWORD), owner))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("Enable");
  }
}
