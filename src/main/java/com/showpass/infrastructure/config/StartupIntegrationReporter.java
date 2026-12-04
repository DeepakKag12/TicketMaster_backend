package com.showpass.infrastructure.config;

import static com.showpass.infrastructure.config.EnvironmentStartupValidator.containsPlaceholder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Logs integration status at startup without revealing secret values. */
@Component
public class StartupIntegrationReporter implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(StartupIntegrationReporter.class);

  private final ShowPassProperties properties;

  public StartupIntegrationReporter(ShowPassProperties properties) {
    this.properties = properties;
  }

  @Override
  public void run(ApplicationArguments args) {
    boolean googleEnabled =
        hasRealValue(properties.security().googleClientId())
            && hasRealValue(properties.security().googleClientSecret());
    boolean stripeEnabled =
        "STRIPE".equalsIgnoreCase(properties.payments().provider())
            && hasRealValue(properties.payments().stripeApiKey());
    boolean discoveryEnabled = hasRealValue(properties.integrations().ticketmasterApiKey());
    boolean cloudinaryEnabled =
        "cloudinary".equalsIgnoreCase(properties.integrations().imageStorage())
            && hasRealValue(properties.integrations().cloudinaryUrl());

    log.info(
        "ShowPass integrations initialized | paymentProvider={} (stripeActive={}) |"
            + " emailProvider={} | googleOAuth={} | discoveryImport={} | imageStorage={}"
            + " (cloudinaryActive={})",
        properties.payments().provider(),
        stripeEnabled,
        properties.email().provider(),
        googleEnabled ? "enabled" : "disabled (placeholder credentials)",
        discoveryEnabled ? "enabled" : "disabled (placeholder key)",
        properties.integrations().imageStorage(),
        cloudinaryEnabled);
  }

  private boolean hasRealValue(String value) {
    return value != null && !value.isBlank() && !containsPlaceholder(value);
  }
}
