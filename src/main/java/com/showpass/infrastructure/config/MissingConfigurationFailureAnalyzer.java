package com.showpass.infrastructure.config;

import com.showpass.infrastructure.config.EnvironmentStartupValidator.MissingConfigurationException;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** Formats MissingConfigurationException into an actionable startup diagnostic banner. */
public class MissingConfigurationFailureAnalyzer
    extends AbstractFailureAnalyzer<MissingConfigurationException> {

  @Override
  protected FailureAnalysis analyze(Throwable rootFailure, MissingConfigurationException cause) {
    StringBuilder description =
        new StringBuilder("Required ShowPass environment configuration is missing or invalid:\n");
    for (String error : cause.errors()) {
      description.append("  * ").append(error).append('\n');
    }
    String action =
        "Copy .env.example to .env (or export the variables above) and run ./scripts/env-check.sh"
            + " to verify.";
    return new FailureAnalysis(description.toString(), action, cause);
  }
}
