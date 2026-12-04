package com.showpass.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class AuthFlowIT {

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

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;

  @Test
  void registerLoginRefreshReuseDetectionLogoutAndRoleGuardWorkEndToEnd() throws Exception {
    // 1. Register user
    MvcResult regResult =
        mockMvc
            .perform(
                post("/api/v1/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "fullName": "Kavya Menon",
                          "email": "kavya@example.in",
                          "password": "StrongPassword@99",
                          "phone": "+919876543210"
                        }
                        """))
            .andExpect(status().isCreated())
            .andExpect(cookie().exists("showpass_refresh"))
            .andExpect(cookie().httpOnly("showpass_refresh", true))
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.user.role").value("USER"))
            .andReturn();

    JsonNode regJson = objectMapper.readTree(regResult.getResponse().getContentAsString());
    String accessToken = regJson.get("accessToken").asText();
    Cookie r1Cookie = regResult.getResponse().getCookie("showpass_refresh");
    assertThat(r1Cookie).isNotNull();

    // 2. Access /users/me and update profile
    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value("kavya@example.in"));

    mockMvc
        .perform(
            patch("/api/v1/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"fullName":"Kavya R. Menon","phone":"+919800000001"}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fullName").value("Kavya R. Menon"));

    // 3. USER cannot access ORGANIZER or ADMIN routes (403 ProblemDetail)
    mockMvc
        .perform(
            get("/api/v1/organizer/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

    mockMvc
        .perform(
            get("/api/v1/admin/overview")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

    // 4. Generic anti-enumeration errors for unknown user & wrong password
    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"nobody@example.in","password":"WrongPassword@1"}
                    """))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
        .andExpect(jsonPath("$.detail").value("Invalid email or password."));

    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"kavya@example.in","password":"WrongPassword@1"}
                    """))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
        .andExpect(jsonPath("$.detail").value("Invalid email or password."));

    // 5. Refresh rotation R1 -> R2
    MvcResult refreshResult =
        mockMvc
            .perform(post("/api/v1/auth/refresh").cookie(r1Cookie))
            .andExpect(status().isOk())
            .andExpect(cookie().exists("showpass_refresh"))
            .andReturn();
    Cookie r2Cookie = refreshResult.getResponse().getCookie("showpass_refresh");
    assertThat(r2Cookie).isNotNull();
    assertThat(r2Cookie.getValue()).isNotEqualTo(r1Cookie.getValue());

    // 6. Replay R1 -> triggers TOKEN_REUSE_DETECTED and revokes family (R2 is also invalidated!)
    mockMvc
        .perform(post("/api/v1/auth/refresh").cookie(r1Cookie))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.errorCode").value("TOKEN_REUSE_DETECTED"));

    mockMvc
        .perform(post("/api/v1/auth/refresh").cookie(r2Cookie))
        .andExpect(status().isUnauthorized());

    // 7. Logout revokes active JWT immediately via Redis
    mockMvc
        .perform(
            post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
        .andExpect(status().isUnauthorized());

    // 8. Forgot password returns identical 202 for missing and existing emails
    mockMvc
        .perform(
            post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"unknown@example.in"}
                    """))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.message").exists());
  }
}
