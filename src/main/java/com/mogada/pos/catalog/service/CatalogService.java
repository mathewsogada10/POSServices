package com.mogada.pos.catalog.service;

import com.mogada.pos.audit.service.AuditService;
import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.catalog.dto.CatalogDtos.*;
import com.mogada.pos.catalog.model.Product;
import com.mogada.pos.catalog.repository.ProductRepository;
import com.mogada.pos.common.dto.PageResult;
import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.common.service.CommandService;
import com.mogada.pos.common.util.SearchText;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CatalogService {
  private final ProductRepository products;
  private final AuditService audit;
  private final CommandService commands;

  public ImportResult importProducts(ImportInput input, String key, Actor actor) {
    return commands.once(
        "catalog-import:" + actor.id(),
        key,
        input,
        ImportResult.class,
        () -> {
          input.products().forEach(p -> save(null, p, actor));
          return new ImportResult(input.products().size());
        });
  }

  @Transactional(readOnly = true)
  public PageResult<ProductView> search(
      String q, boolean inactive, boolean low, int page, int size, Actor actor) {
    return PageResult.of(
        products
            .search(
                SearchText.containsPattern(q),
                q,
                productId(q),
                inactive,
                low,
                PageRequest.of(page, size, Sort.by("name", "sku")))
            .map(p -> view(p, actor)));
  }

  @Transactional(readOnly = true)
  public ProductView lookup(String code, Actor actor) {
    var matches = products.lookup(code, productId(code), PageRequest.of(0, 2));
    if (matches.isEmpty())
      throw BusinessException.missing("Active product with this barcode, SKU or item ID");
    if (matches.size() > 1)
      throw BusinessException.conflict(
          "This code identifies more than one product. Select the correct search result.");
    return view(matches.getFirst(), actor);
  }

  private UUID productId(String value) {
    return value.matches(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        ? UUID.fromString(value)
        : null;
  }

  @Transactional
  public ProductView save(UUID id, ProductInput input, Actor actor) {
    Product p =
        id == null
            ? new Product()
            : products.lockById(id).orElseThrow(() -> BusinessException.missing("Product"));
    if (id != null && (input.version() == null || input.version() != p.getVersion()))
      throw BusinessException.conflict("This product changed. Refresh before editing.");
    String before =
        id == null
            ? "New product"
            : "Previous price=" + p.getSellingPrice() + ", active=" + p.isActive();
    p.setSku(input.sku().strip().toUpperCase(Locale.ROOT));
    p.setName(input.name().strip());
    p.setCategory(input.category().strip());
    p.setUnit(input.unit().strip());
    p.getBarcodes().clear();
    input.barcodes().forEach(b -> p.getBarcodes().add(b.strip()));
    p.setSellingPrice(input.sellingPrice());
    p.setTaxRate(input.taxRate());
    p.setReorderLevel(input.reorderLevel());
    p.setActive(input.active());
    products.saveAndFlush(p);
    audit.record(
        actor.username(),
        id == null ? "PRODUCT_CREATED" : "PRODUCT_UPDATED",
        p.getId(),
        before + "; new price=" + p.getSellingPrice() + ", active=" + p.isActive());
    return view(p, actor);
  }

  public static ProductView view(Product p, Actor actor) {
    boolean costs = actor.role().canSeeCost();
    return new ProductView(
        p.getId(),
        p.getVersion(),
        p.getSku(),
        p.getName(),
        p.getCategory(),
        p.getUnit(),
        Set.copyOf(p.getBarcodes()),
        p.getSellingPrice(),
        p.getTaxRate(),
        p.getQuantity(),
        costs ? p.averageCost() : null,
        costs ? p.getInventoryValue() : null,
        p.getReorderLevel(),
        p.isActive());
  }
}
