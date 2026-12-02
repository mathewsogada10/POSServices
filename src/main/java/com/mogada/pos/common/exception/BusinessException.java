package com.mogada.pos.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class BusinessException extends RuntimeException {
  private final HttpStatus status;
  private final String code;

  public BusinessException(HttpStatus status, String code, String message) {
    super(message);
    this.status = status;
    this.code = code;
  }

  public static BusinessException invalid(String message) {
    return new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_OPERATION", message);
  }

  public static BusinessException conflict(String message) {
    return new BusinessException(HttpStatus.CONFLICT, "CONFLICT", message);
  }

  public static BusinessException missing(String resource) {
    return new BusinessException(HttpStatus.NOT_FOUND, "NOT_FOUND", resource + " was not found.");
  }

  public static BusinessException forbidden(String message) {
    return new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
  }
}
