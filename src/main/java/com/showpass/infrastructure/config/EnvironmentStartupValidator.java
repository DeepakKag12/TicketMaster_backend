package com.showpass.infrastructure.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Validates required environment variables early at startup so missing values or production
 * placeholders fail fast with a single, human-readable diagnostics list.
 */
public class EnvironmentStartupValidator implements EnvironmentPostProcessor, Ordered {

  private static final List<String> REQUIRED_ENV_VARS =
      List.of(
          "SERVER_PORT",
          "APP_FRONTEND_BASE_URL",
          "APP_API_BASE_URL",
          "POSTGRES_JDBC_URL",
          "POSTGRES_USERNAME",
          "POSTGRES_PASSWORD",
          "REDIS_HOST",
          "REDIS_PORT",
          "JWT_ACCESS_SECRET",
          "JWT_REFRESH_SECRET",
          "TICKET_QR_HMAC_SECRET",
          "PAYMENT_PROVIDER",
          "EMAIL_PROVIDER",
          "MAIL_FROM_ADDRESS",
          "IMAGE_STORAGE",
          "DEMO_PASSWORD");

  private static final List<String> PROD_NON_PLACEHOLDER_VARS =
      List.of(
          "JWT_ACCESS_SECRET",
          "JWT_REFRESH_SECRET",
          "TICKET_QR_HMAC_SECRET",
          "POSTGRES_PASSWORD",
          "DEMO_PASSWORD");

  @Override
  public void postProcessEnvironment(
      ConfigurableEnvironment environment, SpringApplication application) {
    Set<String> activeProfiles =
        Set.of(
            Arrays.stream(environment.getActiveProfiles())
                .map(p -> p.toLowerCase(Locale.ROOT))
                .toArray(String[]::new));

    if (activeProfiles.contains("test")) {
      return;
    }

    List<String> errors = validate(environment, activeProfiles.contains("prod"));
    if (!errors.isEmpty()) {
      throw new MissingConfigurationException(errors);
    }
  }

  public static List<String> validate(ConfigurableEnvironment environment, boolean prodMode) {
    List<String> errors = new ArrayList<>();

    for (String key : REQUIRED_ENV_VARS) {
      String val = environment.getProperty(key);
      if (val == null || val.isBlank()) {
        errors.add(key + " is missing or blank");
      }
    }

    validateInteger(environment, "SERVER_PORT", 1, 65535, errors);
    validateInteger(environment, "REDIS_PORT", 1, 65535, errors);
    validateInteger(environment, "SEAT_LOCK_TTL_SECONDS", 30, 86400, errors);

    if (prodMode) {
      for (String key : PROD_NON_PLACEHOLDER_VARS) {
        String val = environment.getProperty(key);
        if (containsPlaceholder(val)) {
          errors.add(key + " contains placeholder text (forbidden in prod profile)");
        }
      }
      if ("STRIPE".equalsIgnoreCase(environment.getProperty("PAYMENT_PROVIDER"))) {
        requireRealInProd(environment, "STRIPE_API_KEY", errors);
        requireRealInProd(environment, "STRIPE_WEBHOOK_SECRET", errors);
      }
      if ("cloudinary".equalsIgnoreCase(environment.getProperty("IMAGE_STORAGE"))) {
        requireRealInProd(environment, "CLOUDINARY_URL", errors);
      }
    }

    return errors;
  }

  private static void validateInteger(
      ConfigurableEnvironment env, String key, int min, int max, List<String> errors) {
    String raw = env.getProperty(key);
    if (raw == null || raw.isBlank()) {
      return;
    }
    try {
      int parsed = Integer.parseInt(raw.trim());
      if (parsed < min || parsed > max) {
        errors.add(key + " must be between " + min + " and " + max + " (got " + parsed + ")");
      }
    } catch (NumberFormatException ex) {
      errors.add(key + " must be an integer (got '" + raw + "')");
    }
  }

  private static void requireRealInProd(
      ConfigurableEnvironment env, String key, List<String> errors) {
    String val = env.getProperty(key);
    if (val == null || val.isBlank() || containsPlaceholder(val)) {
      errors.add(key + " must be set to a real value in prod profile");
    }
  }

  public static boolean containsPlaceholder(String value) {
    if (value == null) {
      return false;
    }
    String lower = value.toLowerCase(Locale.ROOT);
    return lower.contains("replace_with") || lower.contains("replace_me");
  }

  @Override
  public int getOrder() {
    return Ordered.LOWEST_PRECEDENCE;
  }

  /** Exception thrown when required startup environment variables are missing or invalid. */
  public static class MissingConfigurationException extends RuntimeException {
    private final List<String> errors;

    public MissingConfigurationException(List<String> errors) {
      super(formatMessage(errors));
      this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
      return errors;
    }

    private static String formatMessage(List<String> errors) {
      StringBuilder sb = new StringBuilder("ShowPass startup configuration validation failed:\n");
      for (String error : errors) {
        sb.append("  - ").append(error).append('\n');
      }
      return sb.toString();
    }
  }
}
