package com.showpass.interfaces.rest;

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.showpass.support.SharedTestContainers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HealthAndProblemDetailIT {

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    SharedTestContainers.registerProperties(registry);
  }

  @Autowired private MockMvc mockMvc;

  @Test
  void healthAndReadyReturnOkWithRequestIdHeader() throws Exception {
    mockMvc
        .perform(get("/health"))
        .andExpect(status().isOk())
        .andExpect(header().exists("X-Request-Id"))
        .andExpect(jsonPath("$.status").value("UP"));

    mockMvc
        .perform(get("/ready").header("X-Request-Id", "req-check-123"))
        .andExpect(status().isOk())
        .andExpect(header().string("X-Request-Id", "req-check-123"))
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.components.postgres.status").value("UP"))
        .andExpect(jsonPath("$.components.redis.status").value("UP"));
  }

  @Test
  void protectedEndpointReturnsRfc7807ProblemDetail() throws Exception {
    mockMvc
        .perform(get("/api/v1/users/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(
            header().string("Content-Type", org.hamcrest.Matchers.containsString("problem+json")))
        .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
        .andExpect(jsonPath("$.title").value("Unauthorized"))
        .andExpect(jsonPath("$.requestId", notNullValue()));
  }
}
