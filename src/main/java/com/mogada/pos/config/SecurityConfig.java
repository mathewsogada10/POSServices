package com.mogada.pos.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mogada.pos.auth.dto.Actor;
import com.mogada.pos.auth.security.SessionFilter;
import com.mogada.pos.common.exception.ApiExceptionHandler.Error;
import java.util.Map;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.*;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.*;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  SecurityFilterChain security(HttpSecurity http, SessionFilter sessions, ObjectMapper mapper)
      throws Exception {
    var handler = new CsrfTokenRequestAttributeHandler();
    handler.setCsrfRequestAttributeName(null);
    return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .csrf(
            c ->
                c.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                    .csrfTokenRequestHandler(handler)
                    .ignoringRequestMatchers(
                        r ->
                            r.getHeader("Authorization") != null
                                && r.getHeader("Authorization").startsWith("Bearer "),
                        r ->
                            r.getRequestURI().equals("/api/auth/login")
                                && "android".equals(r.getHeader("X-POS-Client"))))
        .authorizeHttpRequests(
            a ->
                a.requestMatchers("/api/auth/login", "/api/auth/csrf", "/actuator/health", "/error")
                    .permitAll()
                    .requestMatchers("/api/auth/me", "/api/auth/password", "/api/auth/logout")
                    .authenticated()
                    .requestMatchers(
                        "/api/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                    .access(
                        (authentication, context) -> {
                          var auth = authentication.get();
                          boolean allowed =
                              auth != null
                                  && auth.getPrincipal() instanceof Actor actor
                                  && !actor.passwordChangeRequired();
                          if (allowed
                              && (context.getRequest().getRequestURI().startsWith("/v3/")
                                  || context
                                      .getRequest()
                                      .getRequestURI()
                                      .startsWith("/swagger-ui")))
                            allowed =
                                auth.getAuthorities().stream()
                                    .anyMatch(
                                        grant ->
                                            grant.getAuthority().equals("ROLE_ADMIN")
                                                || grant.getAuthority().equals("ROLE_MANAGER"));
                          return new AuthorizationDecision(allowed);
                        })
                    .requestMatchers(
                        HttpMethod.GET,
                        "/",
                        "/index.html",
                        "/favicon.svg",
                        "/assets/**",
                        "/dashboard",
                        "/checkout",
                        "/inventory",
                        "/purchasing",
                        "/till",
                        "/sales",
                        "/reports",
                        "/team",
                        "/settings")
                    .permitAll()
                    .anyRequest()
                    .denyAll())
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint(
                        (req, res, ex) -> {
                          res.setStatus(401);
                          res.setContentType("application/json");
                          mapper.writeValue(
                              res.getWriter(),
                              new Error("UNAUTHENTICATED", "Please sign in.", Map.of()));
                        })
                    .accessDeniedHandler(
                        (req, res, ex) -> {
                          res.setStatus(403);
                          res.setContentType("application/json");
                          var authentication =
                              SecurityContextHolder.getContext().getAuthentication();
                          boolean changeRequired =
                              authentication != null
                                  && authentication.getPrincipal() instanceof Actor actor
                                  && actor.passwordChangeRequired();
                          mapper.writeValue(
                              res.getWriter(),
                              new Error(
                                  changeRequired ? "PASSWORD_CHANGE_REQUIRED" : "FORBIDDEN",
                                  changeRequired
                                      ? "Set a new password before accessing the workspace."
                                      : "Permission denied or security token expired. Refresh and retry.",
                                  Map.of()));
                        }))
        .headers(
            h ->
                h.contentSecurityPolicy(
                    c ->
                        c.policyDirectives(
                            "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'")))
        .addFilterBefore(sessions, UsernamePasswordAuthenticationFilter.class)
        .build();
  }
}
