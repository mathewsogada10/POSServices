package com.mogada.pos.catalog.controller;

import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.catalog.dto.CatalogDtos.*;
import com.mogada.pos.catalog.service.CatalogService;
import com.mogada.pos.common.dto.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@Validated
public class ProductController {
  private final CatalogService catalog;
  private final com.mogada.pos.common.service.CommandService commands;

  @GetMapping
  PageResult<ProductView> products(
      @RequestParam(defaultValue = "") @Size(max = 150) String q,
      @RequestParam(defaultValue = "false") boolean inactive,
      @RequestParam(defaultValue = "false") boolean low,
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size,
      @AuthenticationPrincipal Actor actor) {
    return catalog.search(q.strip(), inactive, low, page, size, actor);
  }

  @GetMapping("/lookup")
  ProductView lookup(
      @RequestParam @NotBlank @Size(max = 150) String code, @AuthenticationPrincipal Actor actor) {
    return catalog.lookup(code.strip(), actor);
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  @ResponseStatus(HttpStatus.CREATED)
  ProductView create(
      @Valid @RequestBody ProductInput input,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @AuthenticationPrincipal Actor actor) {
    return commands.once(
        "product-create:" + actor.id(),
        key,
        input,
        ProductView.class,
        () -> catalog.save(null, input, actor));
  }

  @PostMapping("/import")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  ImportResult importProducts(
      @Valid @RequestBody ImportInput input,
      @RequestHeader("Idempotency-Key") String key,
      @AuthenticationPrincipal Actor actor) {
    return catalog.importProducts(input, key, actor);
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
  ProductView update(
      @PathVariable UUID id,
      @Valid @RequestBody ProductInput input,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @AuthenticationPrincipal Actor actor) {
    return commands.once(
        "product-update:" + id + ":" + actor.id(),
        key,
        input,
        ProductView.class,
        () -> catalog.save(id, input, actor));
  }
}
