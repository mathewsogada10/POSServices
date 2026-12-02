package com.mogada.pos.audit.service;

import com.mogada.pos.audit.model.AuditEvent;
import com.mogada.pos.audit.repository.AuditRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditService {
  private final AuditRepository repository;

  public void record(String actor, String action, Object reference, String detail) {
    var event = new AuditEvent();
    event.setActor(actor);
    event.setAction(action);
    event.setReference(reference.toString());
    event.setDetail(detail);
    repository.save(event);
  }
}
