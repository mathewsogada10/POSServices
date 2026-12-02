package com.mogada.pos.auth.dto;

import com.mogada.pos.auth.model.Role;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {
  private AuthDtos() {}

  public record Login(
      @NotBlank @Size(max = 50) String username,
      @NotBlank @Size(max = 128) String password,
      boolean android) {}

  public record Session(Actor user, String token, Instant expiresAt) {}

  public record UserView(
      UUID id,
      String username,
      String displayName,
      Role role,
      boolean active,
      boolean passwordChangeRequired) {}

  public record ResetPassword(@NotBlank @Size(max = 128) String currentPassword) {}

  public record PasswordReset(String username, String temporaryPassword, Instant expiresAt) {}

  public record CreateUser(
      @Pattern(regexp = "[a-zA-Z0-9._-]{3,50}") @NotNull String username,
      @NotBlank @Size(max = 100) String displayName,
      @NotNull Role role,
      @NotBlank @Size(min = 12, max = 72) String password) {}

  public record UserState(boolean active) {}

  public record ChangePassword(
      @NotBlank @Size(max = 128) String currentPassword,
      @Size(min = 12, max = 72) @NotBlank String newPassword) {}
}
