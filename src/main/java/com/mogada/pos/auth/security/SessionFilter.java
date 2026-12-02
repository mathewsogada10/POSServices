package com.mogada.pos.auth.security;

import com.mogada.pos.auth.repository.SessionRepository;
import com.mogada.pos.auth.service.AuthService;
import com.mogada.pos.common.service.CommandService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@RequiredArgsConstructor
public class SessionFilter extends OncePerRequestFilter {
  public static final String COOKIE = "POS_SESSION";
  private final SessionRepository sessions;

  public static String token(HttpServletRequest request) {
    String authorization = request.getHeader("Authorization");
    if (authorization != null)
      return authorization.startsWith("Bearer ") ? authorization.substring(7) : null;
    if (request.getCookies() != null)
      for (Cookie cookie : request.getCookies())
        if (COOKIE.equals(cookie.getName())) return cookie.getValue();
    return null;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String token = token(request);
    if (token != null && token.length() <= 100) {
      sessions
          .findByTokenHashAndExpiresAtAfter(CommandService.hash(token), Instant.now())
          .filter(s -> s.getUser().isActive())
          .ifPresent(
              s -> {
                var actor = AuthService.actor(s.getUser());
                var auth =
                    new UsernamePasswordAuthenticationToken(
                        actor,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + actor.role().name())));
                SecurityContextHolder.getContext().setAuthentication(auth);
              });
    }
    chain.doFilter(request, response);
  }
}
