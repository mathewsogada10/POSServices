package com.mogada.pos.auth.security;

import com.mogada.pos.common.exception.BusinessException;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class LoginThrottle {
  private record Window(long minute, int attempts) {}

  private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

  public void check(String address) {
    long minute = Instant.now().getEpochSecond() / 60;
    if (windows.size() > 10000) windows.entrySet().removeIf(e -> e.getValue().minute() < minute);
    if (windows.size() > 10000 && !windows.containsKey(address))
      throw new BusinessException(
          HttpStatus.TOO_MANY_REQUESTS,
          "LOGIN_LIMIT",
          "Sign-in capacity reached. Try again shortly.");
    Window window =
        windows.compute(
            address,
            (k, old) ->
                old == null || old.minute() != minute
                    ? new Window(minute, 1)
                    : new Window(minute, old.attempts() + 1));
    if (window.attempts() > 20)
      throw new BusinessException(
          HttpStatus.TOO_MANY_REQUESTS,
          "LOGIN_LIMIT",
          "Too many sign-in attempts. Try again in a minute.");
  }
}
