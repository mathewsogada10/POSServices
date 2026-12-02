package com.mogada.pos.common.exception;

import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler {
  public record Error(String code, String message, Map<String, String> fields) {}

  @ExceptionHandler(BusinessException.class)
  ResponseEntity<Error> business(BusinessException e) {
    return ResponseEntity.status(e.getStatus())
        .body(new Error(e.getCode(), e.getMessage(), Map.of()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<Error> validation(MethodArgumentNotValidException e) {
    Map<String, String> fields = new LinkedHashMap<>();
    e.getBindingResult()
        .getFieldErrors()
        .forEach(f -> fields.putIfAbsent(f.getField(), f.getDefaultMessage()));
    return ResponseEntity.badRequest()
        .body(new Error("VALIDATION", "Please correct the highlighted fields.", fields));
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class,
    ConstraintViolationException.class
  })
  ResponseEntity<Error> malformed(Exception e) {
    return ResponseEntity.badRequest()
        .body(
            new Error(
                "INVALID_REQUEST", "The request contains missing or invalid values.", Map.of()));
  }

  @ExceptionHandler({
    DataIntegrityViolationException.class,
    PessimisticLockingFailureException.class
  })
  ResponseEntity<Error> conflict(Exception e) {
    log.warn("Database operation rejected: {}", e.getClass().getSimpleName());
    return ResponseEntity.status(409)
        .body(
            new Error(
                "CONFLICT",
                "A duplicate reference or concurrent update was detected. Refresh and retry with the same request key.",
                Map.of()));
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<Error> denied() {
    return ResponseEntity.status(403)
        .body(new Error("FORBIDDEN", "You do not have permission for this action.", Map.of()));
  }
}
