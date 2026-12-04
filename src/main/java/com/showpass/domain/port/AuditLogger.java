package com.showpass.domain.port;

import java.util.Map;
import java.util.UUID;

/** Append-only audit log port for security and administrative events. */
public interface AuditLogger {

  void log(
      UUID actorId,
      String action,
      String targetType,
      UUID targetId,
      Map<String, Object> metadata,
      String ipAddress);
}
