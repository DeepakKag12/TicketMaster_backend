package com.showpass.application.service;

import com.showpass.domain.port.Clock;
import com.showpass.domain.port.DependencyProbe;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Application service aggregating liveness and dependency readiness checks. */
@Service
public class ReadinessService {

  private final List<DependencyProbe> probes;
  private final Clock clock;

  public ReadinessService(List<DependencyProbe> probes, Clock clock) {
    this.probes = List.copyOf(probes);
    this.clock = clock;
  }

  public HealthSnapshot liveness() {
    return new HealthSnapshot("UP", clock.now(), Map.of());
  }

  public HealthSnapshot readiness() {
    Map<String, ComponentStatus> components = new LinkedHashMap<>();
    boolean allUp = true;
    for (DependencyProbe probe : probes) {
      DependencyProbe.ProbeStatus status = probe.check();
      if (!status.up()) {
        allUp = false;
      }
      components.put(
          probe.componentName(), new ComponentStatus(status.up() ? "UP" : "DOWN", status.detail()));
    }
    return new HealthSnapshot(allUp ? "UP" : "DOWN", clock.now(), components);
  }

  public record HealthSnapshot(
      String status, Instant timestamp, Map<String, ComponentStatus> components) {
    public boolean isReady() {
      return "UP".equals(status);
    }
  }

  public record ComponentStatus(String status, String detail) {}
}
