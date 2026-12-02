package com.mogada.pos.auth.security;

import com.mogada.pos.common.exception.BusinessException;
import java.nio.charset.StandardCharsets;

public final class PasswordPolicy {
  private PasswordPolicy() {}

  public static boolean withinBcryptLimit(String password) {
    return password.getBytes(StandardCharsets.UTF_8).length <= 72;
  }

  public static void validate(String password) {
    if (password.length() < 12 || !withinBcryptLimit(password)) {
      throw BusinessException.invalid(
          "Passwords must contain at least 12 characters and no more than 72 UTF-8 bytes.");
    }
  }
}
