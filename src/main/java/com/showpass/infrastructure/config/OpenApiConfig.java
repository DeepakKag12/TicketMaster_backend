package com.showpass.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configures springdoc-openapi metadata and JWT bearer security schema. */
@Configuration
public class OpenApiConfig {

  @Bean
  public OpenAPI showPassOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("ShowPass API")
                .version("0.1.0")
                .description(
                    "High-concurrency ticketing platform REST API. Contract source of truth is"
                        + " docs/api/openapi.yaml."))
        .components(
            new Components()
                .addSecuritySchemes(
                    "bearerAuth",
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
  }
}
