package com.showpass.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class EnvironmentStartupValidatorTest {

  @Test
  void reportsReadableListOfAllMissingRequiredVariables() {
    MockEnvironment env = new MockEnvironment();

    List<String> errors = EnvironmentStartupValidator.validate(env, false);

    assertThat(errors)
        .anyMatch(e -> e.contains("POSTGRES_JDBC_URL"))
        .anyMatch(e -> e.contains("JWT_ACCESS_SECRET"))
        .anyMatch(e -> e.contains("PAYMENT_PROVIDER"));
  }

  @Test
  void rejectsPlaceholderSecretsInProdProfile() {
    MockEnvironment env = validDevEnvironment();
    env.setProperty("JWT_ACCESS_SECRET", "replace_with_real_secret");
    env.setProperty("TICKET_QR_HMAC_SECRET", "REPLACE_ME_IN_PROD");

    List<String> prodErrors = EnvironmentStartupValidator.validate(env, true);
    List<String> devErrors = EnvironmentStartupValidator.validate(env, false);

    assertThat(devErrors).isEmpty();
    assertThat(prodErrors)
        .anyMatch(e -> e.contains("JWT_ACCESS_SECRET"))
        .anyMatch(e -> e.contains("TICKET_QR_HMAC_SECRET"));
  }

  private MockEnvironment validDevEnvironment() {
    MockEnvironment env = new MockEnvironment();
    env.setProperty("SERVER_PORT", "8080");
    env.setProperty("APP_FRONTEND_BASE_URL", "http://localhost:5173");
    env.setProperty("APP_API_BASE_URL", "http://localhost:8080");
    env.setProperty("POSTGRES_JDBC_URL", "jdbc:postgresql://localhost:5432/showpass_db");
    env.setProperty("POSTGRES_USERNAME", "showpass");
    env.setProperty("POSTGRES_PASSWORD", "secret123");
    env.setProperty("REDIS_HOST", "localhost");
    env.setProperty("REDIS_PORT", "6379");
    env.setProperty("JWT_ACCESS_SECRET", "real_access_secret_value");
    env.setProperty("JWT_REFRESH_SECRET", "real_refresh_secret_value");
    env.setProperty("TICKET_QR_HMAC_SECRET", "real_qr_hmac_secret");
    env.setProperty("SEAT_LOCK_TTL_SECONDS", "600");
    env.setProperty("PAYMENT_PROVIDER", "MOCK");
    env.setProperty("EMAIL_PROVIDER", "console");
    env.setProperty("MAIL_FROM_ADDRESS", "tickets@showpass.local");
    env.setProperty("IMAGE_STORAGE", "local");
    env.setProperty("DEMO_PASSWORD", "Demo@12345");
    return env;
  }
}
