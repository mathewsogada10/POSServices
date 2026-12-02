package com.mogada.pos.common.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import org.springframework.data.domain.Persistable;

@Getter
@MappedSuperclass
public abstract class BaseEntity implements Persistable<UUID> {
  @Id protected UUID id = UUID.randomUUID();

  @Column(nullable = false, updatable = false)
  protected Instant createdAt = Instant.now();

  @Transient private boolean newEntity = true;

  @Override
  @JsonIgnore
  public boolean isNew() {
    return newEntity;
  }

  @PostLoad
  @PostPersist
  void markPersisted() {
    newEntity = false;
  }

  public void timestamp(Instant timestamp) {
    createdAt = timestamp;
  }
}
