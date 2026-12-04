package com.showpass;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point for the ShowPass API service. */
@SpringBootApplication
@ConfigurationPropertiesScan("com.showpass.infrastructure.config")
public class ShowPassApplication {

  public static void main(String[] args) {
    SpringApplication.run(ShowPassApplication.class, args);
  }
}
