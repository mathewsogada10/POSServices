package com.mogada.pos.auth.controller;

import com.mogada.pos.auth.dto.*;
import com.mogada.pos.auth.dto.AuthDtos.*;
import com.mogada.pos.auth.security.*;
import com.mogada.pos.auth.service.AuthService;
import com.mogada.pos.config.PosProperties;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
  private final AuthService auth;
  private final PosProperties properties;
  private final LoginThrottle throttle;
  private final com.mogada.pos.common.service.CommandService commands;

  @GetMapping("/csrf")
  Map<String, String> csrf(CsrfToken token) {
    return Map.of("token", token.getToken(), "headerName", token.getHeaderName());
  }

  @PostMapping("/login")
  Session login(
      @Valid @RequestBody Login input, HttpServletRequest request, HttpServletResponse response) {
    throttle.check(request.getRemoteAddr());
    Session session = auth.login(input);
    if (input.android()) return session;
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        cookie(session.token(), Duration.ofHours(properties.getSessionHours())).toString());
    return new Session(session.user(), null, session.expiresAt());
  }

  @GetMapping("/me")
  Actor me(@AuthenticationPrincipal Actor actor) {
    return actor;
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void logout(
      HttpServletRequest request,
      HttpServletResponse response,
      @AuthenticationPrincipal Actor actor) {
    auth.logout(SessionFilter.token(request), actor);
    response.addHeader(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
  }

  @GetMapping("/users")
  @PreAuthorize("hasRole('ADMIN')")
  List<UserView> users() {
    return auth.listUsers();
  }

  @PostMapping("/users")
  @PreAuthorize("hasRole('ADMIN')")
  @ResponseStatus(HttpStatus.CREATED)
  UserView create(@Valid @RequestBody CreateUser input, @AuthenticationPrincipal Actor actor) {
    return auth.createUser(input, actor);
  }

  @PatchMapping("/users/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  UserView state(
      @PathVariable UUID id,
      @RequestBody UserState input,
      @RequestHeader(value = "Idempotency-Key", required = false) String key,
      @AuthenticationPrincipal Actor actor) {
    return commands.once(
        "user-state:" + id + ":" + actor.id(),
        key,
        input,
        UserView.class,
        () -> auth.setActive(id, input.active(), actor));
  }

  @PostMapping("/password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void password(
      @Valid @RequestBody ChangePassword input,
      @AuthenticationPrincipal Actor actor,
      HttpServletResponse response) {
    auth.changePassword(input, actor);
    response.addHeader(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
  }

  @PostMapping("/users/{id}/password-reset")
  @PreAuthorize("hasRole('ADMIN')")
  ResponseEntity<PasswordReset> resetPassword(
      @PathVariable UUID id,
      @Valid @RequestBody ResetPassword input,
      @AuthenticationPrincipal Actor actor,
      HttpServletRequest request) {
    throttle.check(request.getRemoteAddr());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(auth.resetPassword(id, input, actor));
  }

  private ResponseCookie cookie(String token, Duration age) {
    return ResponseCookie.from(SessionFilter.COOKIE, token)
        .httpOnly(true)
        .secure(properties.isSecureCookies())
        .sameSite("Strict")
        .path("/")
        .maxAge(age)
        .build();
  }
}
