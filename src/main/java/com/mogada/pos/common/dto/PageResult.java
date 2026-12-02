package com.mogada.pos.common.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record PageResult<T>(List<T> items, long total, int page, int size, int pages) {
  public static <T> PageResult<T> of(Page<T> page) {
    return new PageResult<>(
        page.getContent(),
        page.getTotalElements(),
        page.getNumber(),
        page.getSize(),
        page.getTotalPages());
  }
}
