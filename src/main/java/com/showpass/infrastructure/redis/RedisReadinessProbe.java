package com.showpass.infrastructure.redis;

import com.showpass.domain.port.DependencyProbe;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Component;

/** Readiness probe verifying Redis connectivity via PING. */
@Component
public class RedisReadinessProbe implements DependencyProbe {

  private final RedisConnectionFactory connectionFactory;

  public RedisReadinessProbe(RedisConnectionFactory connectionFactory) {
    this.connectionFactory = connectionFactory;
  }

  @Override
  public String componentName() {
    return "redis";
  }

  @Override
  public ProbeStatus check() {
    try (RedisConnection connection = connectionFactory.getConnection()) {
      String pong = connection.ping();
      if ("PONG".equalsIgnoreCase(pong)) {
        return ProbeStatus.healthy("PONG");
      }
      return ProbeStatus.unhealthy("unexpected ping response: " + pong);
    } catch (Exception ex) {
      return ProbeStatus.unhealthy(ex.getClass().getSimpleName());
    }
  }
}
