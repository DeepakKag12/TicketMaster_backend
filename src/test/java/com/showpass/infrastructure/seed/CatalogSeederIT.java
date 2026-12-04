package com.showpass.infrastructure.seed;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
@ActiveProfiles({"test", "seed"})
class CatalogSeederIT {

  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

  @Container
  static final GenericContainer<?> REDIS =
      new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.data.redis.host", REDIS::getHost);
    registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
    registry.add("spring.flyway.user", POSTGRES::getUsername);
    registry.add("spring.flyway.password", POSTGRES::getPassword);
  }

  @Autowired private JdbcTemplate jdbc;
  @Autowired private CatalogSeeder seeder;

  @Test
  void seederIsIdempotentAndLoadsExpectedCatalogAndDemoUsers() {
    Integer citiesFirst = jdbc.queryForObject("SELECT COUNT(*) FROM cities", Integer.class);
    Integer venuesFirst = jdbc.queryForObject("SELECT COUNT(*) FROM venues", Integer.class);
    Integer attractionsFirst =
        jdbc.queryForObject("SELECT COUNT(*) FROM attractions", Integer.class);
    Integer eventsFirst = jdbc.queryForObject("SELECT COUNT(*) FROM events", Integer.class);
    Integer showSeatsFirst = jdbc.queryForObject("SELECT COUNT(*) FROM show_seats", Integer.class);

    assertThat(citiesFirst).isGreaterThanOrEqualTo(8);
    assertThat(venuesFirst).isGreaterThanOrEqualTo(15);
    assertThat(attractionsFirst).isGreaterThanOrEqualTo(25);
    assertThat(eventsFirst).isGreaterThanOrEqualTo(70);
    assertThat(showSeatsFirst).isGreaterThan(5000);

    // Run seeder a second time to verify idempotency
    seeder.run(new DefaultApplicationArguments());

    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cities", Integer.class))
        .isEqualTo(citiesFirst);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM venues", Integer.class))
        .isEqualTo(venuesFirst);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM events", Integer.class))
        .isEqualTo(eventsFirst);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM show_seats", Integer.class))
        .isEqualTo(showSeatsFirst);

    Integer demoCount =
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM users WHERE email IN"
                + " ('user@showpass.dev','organizer@showpass.dev','admin@showpass.dev')",
            Integer.class);
    assertThat(demoCount).isEqualTo(3);
  }
}
