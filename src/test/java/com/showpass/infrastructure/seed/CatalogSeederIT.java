package com.showpass.infrastructure.seed;

import static org.assertj.core.api.Assertions.assertThat;

import com.showpass.support.SharedTestContainers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles({"test", "seed"})
class CatalogSeederIT {

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    SharedTestContainers.registerProperties(registry);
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
