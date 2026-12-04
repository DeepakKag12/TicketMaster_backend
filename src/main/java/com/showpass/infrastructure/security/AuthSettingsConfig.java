package com.showpass.infrastructure.security;

import com.showpass.application.policy.AuthSettings;
import com.showpass.infrastructure.config.ShowPassProperties;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Bridges validated infrastructure config properties into pure application AuthSettings. */
@Configuration
public class AuthSettingsConfig {

  @Bean
  public AuthSettings authSettings(ShowPassProperties properties) {
    return new AuthSettings(
        properties.security().jwtRefreshExpiryMs(),
        Duration.ofHours(12).toMillis(),
        properties.app().frontendBaseUrl(),
        properties.ticketing().rateLimitWindowSeconds(),
        properties.ticketing().rateLimitMaxRequests());
  }
}
