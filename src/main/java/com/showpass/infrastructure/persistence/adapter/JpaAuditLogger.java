package com.showpass.infrastructure.persistence.adapter;

import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.Clock;
import com.showpass.infrastructure.persistence.entity.AuditLogEntity;
import com.showpass.infrastructure.persistence.repository.AuditLogJpaRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** PostgreSQL append-only audit logger adapter. */
@Component
public class JpaAuditLogger implements AuditLogger {

  private final AuditLogJpaRepository repository;
  private final Clock clock;

  public JpaAuditLogger(AuditLogJpaRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  @Override
  public void log(
      UUID actorId,
      String action,
      String targetType,
      UUID targetId,
      Map<String, Object> metadata,
      String ipAddress) {
    repository.save(
        new AuditLogEntity(
            UUID.randomUUID(),
            actorId,
            action,
            targetType,
            targetId,
            metadata == null ? Map.of() : metadata,
            ipAddress,
            clock.now()));
  }
}
