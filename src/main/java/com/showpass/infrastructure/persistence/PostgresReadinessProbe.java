package com.showpass.infrastructure.persistence;

import com.showpass.domain.port.DependencyProbe;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Readiness probe verifying PostgreSQL connectivity with a lightweight SELECT 1 query. */
@Component
public class PostgresReadinessProbe implements DependencyProbe {

  private final JdbcTemplate jdbcTemplate;

  public PostgresReadinessProbe(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public String componentName() {
    return "postgres";
  }

  @Override
  public ProbeStatus check() {
    try {
      Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
      if (Integer.valueOf(1).equals(result)) {
        return ProbeStatus.healthy("reachable");
      }
      return ProbeStatus.unhealthy("unexpected SELECT 1 result: " + result);
    } catch (Exception ex) {
      return ProbeStatus.unhealthy(ex.getClass().getSimpleName());
    }
  }
}
