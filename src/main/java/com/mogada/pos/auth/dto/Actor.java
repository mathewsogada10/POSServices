package com.mogada.pos.auth.dto;

import com.mogada.pos.auth.model.Role;
import java.util.UUID;

public record Actor(
    UUID id, String username, String displayName, Role role, boolean passwordChangeRequired) {
  public Actor(UUID id, String username, String displayName, Role role) {
    this(id, username, displayName, role, false);
  }
}
