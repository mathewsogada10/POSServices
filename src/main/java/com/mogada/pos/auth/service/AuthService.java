package com.mogada.pos.auth.service;

import com.mogada.pos.audit.service.AuditService;
import com.mogada.pos.auth.dto.*;
import com.mogada.pos.auth.dto.AuthDtos.*;
import com.mogada.pos.auth.model.*;
import com.mogada.pos.auth.repository.*;
import com.mogada.pos.auth.security.PasswordPolicy;
import com.mogada.pos.common.exception.BusinessException;
import com.mogada.pos.common.service.CommandService;
import com.mogada.pos.config.PosProperties;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {
  private final UserRepository users;
  private final SessionRepository sessions;
  private final PasswordEncoder passwords;
  private final PosProperties properties;
  private final AuditService audit;
  private final SecureRandom random = new SecureRandom();

  @Transactional
  public Session login(Login request) {
    UserAccount user =
        users.lockByUsername(request.username().toLowerCase(Locale.ROOT)).orElse(null);
    if (!PasswordPolicy.withinBcryptLimit(request.password())
        || user == null
        || !passwords.matches(request.password(), user.getPasswordHash())
        || !user.isActive()
        || (user.isPasswordChangeRequired()
            && !user.getTemporaryPasswordExpiresAt().isAfter(Instant.now()))) {
      throw new BusinessException(
          HttpStatus.UNAUTHORIZED, "INVALID_LOGIN", "The username or password is incorrect.");
    }
    sessions.deleteByExpiresAtBefore(Instant.now());
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    var session = new LoginSession();
    session.setUser(user);
    session.setTokenHash(CommandService.hash(token));
    session.setExpiresAt(Instant.now().plus(Duration.ofHours(properties.getSessionHours())));
    if (user.isPasswordChangeRequired()
        && user.getTemporaryPasswordExpiresAt().isBefore(session.getExpiresAt()))
      session.setExpiresAt(user.getTemporaryPasswordExpiresAt());
    sessions.save(session);
    audit.record(user.getUsername(), "LOGIN", user.getId(), "Session created");
    return new Session(actor(user), token, session.getExpiresAt());
  }

  @Transactional
  public void logout(String token, Actor actor) {
    if (token != null) sessions.deleteByTokenHash(CommandService.hash(token));
    audit.record(actor.username(), "LOGOUT", actor.id(), "Session revoked");
  }

  @Transactional(readOnly = true)
  public List<UserView> listUsers() {
    return users.findAllByOrderByUsernameAsc().stream().map(AuthService::view).toList();
  }

  @Transactional
  public UserView createUser(CreateUser request, Actor actor) {
    PasswordPolicy.validate(request.password());
    String username = request.username().toLowerCase(Locale.ROOT);
    if (users.findByUsername(username).isPresent())
      throw BusinessException.conflict("This username is already in use.");
    var user = new UserAccount();
    user.setUsername(username);
    user.setDisplayName(request.displayName().strip());
    user.setRole(request.role());
    user.setPasswordHash(passwords.encode(request.password()));
    users.save(user);
    audit.record(actor.username(), "USER_CREATED", user.getId(), "Role: " + user.getRole());
    return view(user);
  }

  @Transactional
  public UserView setActive(UUID id, boolean active, Actor actor) {
    if (id.equals(actor.id()))
      throw BusinessException.invalid("You cannot disable your own account.");
    var user = users.lockById(id).orElseThrow(() -> BusinessException.missing("User"));
    user.setActive(active);
    if (!active) sessions.deleteByUserId(id);
    audit.record(actor.username(), "USER_STATE", id, "Active: " + active);
    return view(user);
  }

  @Transactional
  public void changePassword(ChangePassword input, Actor actor) {
    PasswordPolicy.validate(input.newPassword());
    var user = users.lockById(actor.id()).orElseThrow(() -> BusinessException.missing("User"));
    if (!user.isActive()
        || (user.isPasswordChangeRequired()
            && !user.getTemporaryPasswordExpiresAt().isAfter(Instant.now())))
      throw new BusinessException(
          HttpStatus.UNAUTHORIZED,
          "INVALID_LOGIN",
          "Your temporary password expired or your account is disabled. Contact an administrator.");
    if (!PasswordPolicy.withinBcryptLimit(input.currentPassword())
        || !passwords.matches(input.currentPassword(), user.getPasswordHash()))
      throw BusinessException.invalid("The current password is incorrect.");
    if (passwords.matches(input.newPassword(), user.getPasswordHash()))
      throw BusinessException.invalid(
          "Choose a new password different from your current or temporary password.");
    user.setPasswordHash(passwords.encode(input.newPassword()));
    user.setPasswordChangeRequired(false);
    user.setTemporaryPasswordExpiresAt(null);
    sessions.deleteByUserId(actor.id());
    audit.record(actor.username(), "PASSWORD_CHANGED", actor.id(), "All sessions revoked");
  }

  @Transactional
  public PasswordReset resetPassword(UUID id, ResetPassword input, Actor actor) {
    if (actor.role() != Role.ADMIN)
      throw new BusinessException(
          HttpStatus.FORBIDDEN, "FORBIDDEN", "Only administrators can reset passwords.");
    if (id.equals(actor.id()))
      throw BusinessException.invalid(
          "Use Change your password for your own account. Another administrator must perform a forgotten-password reset.");
    var administrator =
        users.findById(actor.id()).orElseThrow(() -> BusinessException.missing("Administrator"));
    if (!administrator.isActive()
        || administrator.getRole() != Role.ADMIN
        || administrator.isPasswordChangeRequired())
      throw BusinessException.forbidden(
          "An active administrator with a permanent password must authorize this reset.");
    if (!PasswordPolicy.withinBcryptLimit(input.currentPassword())
        || !passwords.matches(input.currentPassword(), administrator.getPasswordHash()))
      throw BusinessException.invalid("Your administrator password is incorrect.");
    var user = users.lockById(id).orElseThrow(() -> BusinessException.missing("User"));
    if (!user.isActive())
      throw BusinessException.invalid("Enable this account before resetting its password.");
    byte[] bytes = new byte[18];
    random.nextBytes(bytes);
    String temporary = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant expires = Instant.now().plus(Duration.ofHours(24));
    user.setPasswordHash(passwords.encode(temporary));
    user.setPasswordChangeRequired(true);
    user.setTemporaryPasswordExpiresAt(expires);
    sessions.deleteByUserId(id);
    audit.record(
        actor.username(),
        "PASSWORD_RESET",
        id,
        "Temporary password issued; expires=" + expires + "; all sessions revoked");
    return new PasswordReset(user.getUsername(), temporary, expires);
  }

  public static Actor actor(UserAccount u) {
    return new Actor(
        u.getId(), u.getUsername(), u.getDisplayName(), u.getRole(), u.isPasswordChangeRequired());
  }

  private static UserView view(UserAccount u) {
    return new UserView(
        u.getId(),
        u.getUsername(),
        u.getDisplayName(),
        u.getRole(),
        u.isActive(),
        u.isPasswordChangeRequired());
  }
}
