package com.showpass.infrastructure.config;

import com.showpass.domain.port.Clock;
import java.time.Instant;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Provides the system UTC Clock bean implementing the domain Clock port. */
@Configuration
public class ClockConfig {

  @Bean
  public Clock clock() {
    return Instant::now;
  }
}
