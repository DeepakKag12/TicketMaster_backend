package com.showpass.interfaces.rest.controller;

import com.showpass.application.service.ReadinessService;
import com.showpass.application.service.ReadinessService.HealthSnapshot;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes lightweight liveness (/health) and dependency readiness (/ready) endpoints. */
@RestController
@Tag(name = "Health", description = "Service liveness and readiness probes")
public class HealthController {

  private final ReadinessService readinessService;

  public HealthController(ReadinessService readinessService) {
    this.readinessService = readinessService;
  }

  @GetMapping("/health")
  @Operation(summary = "Liveness check")
  public ResponseEntity<HealthSnapshot> health() {
    return ResponseEntity.ok(readinessService.liveness());
  }

  @GetMapping("/ready")
  @Operation(summary = "Readiness check verifying PostgreSQL and Redis")
  public ResponseEntity<HealthSnapshot> ready() {
    HealthSnapshot snapshot = readinessService.readiness();
    HttpStatus status = snapshot.isReady() ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
    return ResponseEntity.status(status).body(snapshot);
  }
}
