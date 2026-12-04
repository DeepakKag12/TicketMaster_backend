package com.showpass.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.showpass.application.usecase.demand.WaitingRoomService;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.TokenSigner;
import com.showpass.support.SharedTestContainers;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"test", "seed"})
class WaitingRoomAndPricingIT {

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    SharedTestContainers.registerProperties(registry);
  }

  @Autowired private TestRestTemplate restTemplate;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TokenSigner tokenSigner;
  @Autowired private WaitingRoomService waitingRoomService;

  @Test
  void highDemandQueueBlocksHoldUntilAdmittedThenSupportsPromoAndRateLimit() {
    UUID showtimeId =
        jdbc.queryForObject(
            """
            SELECT st.id
            FROM showtimes st
            JOIN events e ON e.id = st.event_id
            WHERE st.status = 'ON_SALE'
              AND e.is_high_demand = TRUE
              AND EXISTS (
                  SELECT 1 FROM show_seats ss
                  WHERE ss.showtime_id = st.id AND ss.status = 'AVAILABLE'
              )
            LIMIT 1
            """,
            UUID.class);
    UUID seatId =
        jdbc.queryForObject(
            "SELECT seat_id FROM show_seats WHERE showtime_id = ? AND status = 'AVAILABLE' LIMIT 1",
            UUID.class,
            showtimeId);

    UUID uid = UUID.randomUUID();
    String email = "queuefan." + uid + "@test.showpass.dev";
    jdbc.update(
        "INSERT INTO users (id, full_name, email, role) VALUES (?, 'Queue Fan', ?, 'USER')",
        uid,
        email);
    String jwt =
        tokenSigner.issueAccessToken(new AuthenticatedPrincipal(uid, email, Role.USER)).token();

    // 1. Holding without queue admission token on high-demand showtime -> 403
    HttpHeaders authHeaders = bearerHeaders(jwt);
    authHeaders.set("Idempotency-Key", "q-fail-" + UUID.randomUUID());
    ResponseEntity<JsonNode> blocked =
        restTemplate.exchange(
            "/api/v1/showtimes/" + showtimeId + "/holds",
            HttpMethod.POST,
            new HttpEntity<>(Map.of("mode", "MANUAL", "seatIds", List.of(seatId)), authHeaders),
            JsonNode.class);
    assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(blocked.getBody().get("errorCode").asText()).isEqualTo("QUEUE_ADMISSION_REQUIRED");

    // 2. Join queue -> QUEUED position=1
    ResponseEntity<JsonNode> joined =
        restTemplate.exchange(
            "/api/v1/showtimes/" + showtimeId + "/queue/join",
            HttpMethod.POST,
            new HttpEntity<>(bearerHeaders(jwt)),
            JsonNode.class);
    assertThat(joined.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(joined.getBody().get("status").asText()).isEqualTo("QUEUED");
    assertThat(joined.getBody().get("position").asLong()).isGreaterThanOrEqualTo(1L);

    // 3. Admit wave -> ADMITTED with admissionToken
    waitingRoomService.admitActiveRooms();
    ResponseEntity<JsonNode> statusRes =
        restTemplate.exchange(
            "/api/v1/showtimes/" + showtimeId + "/queue/status",
            HttpMethod.GET,
            new HttpEntity<>(bearerHeaders(jwt)),
            JsonNode.class);
    assertThat(statusRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(statusRes.getBody().get("status").asText()).isEqualTo("ADMITTED");
    String admissionToken = statusRes.getBody().get("admissionToken").asText();
    assertThat(admissionToken).isNotBlank();

    // 4. Acquire hold with X-Queue-Admission-Token -> 201 + PriceQuote
    HttpHeaders holdHeaders = bearerHeaders(jwt);
    holdHeaders.set("Idempotency-Key", "q-ok-" + UUID.randomUUID());
    holdHeaders.set("X-Queue-Admission-Token", admissionToken);
    ResponseEntity<JsonNode> holdRes =
        restTemplate.exchange(
            "/api/v1/showtimes/" + showtimeId + "/holds",
            HttpMethod.POST,
            new HttpEntity<>(Map.of("mode", "MANUAL", "seatIds", List.of(seatId)), holdHeaders),
            JsonNode.class);
    assertThat(holdRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    String holdToken = holdRes.getBody().get("holdToken").asText();
    assertThat(holdRes.getBody().get("priceQuote").get("totalFeesMinorUnits").asLong())
        .isGreaterThan(0L);
    assertThat(holdRes.getBody().get("priceQuote").get("taxMinorUnits").asLong()).isGreaterThan(0L);

    // 5. Apply WELCOME10 promo -> discount applied; EXPIRED20 -> 422 PROMO_EXPIRED; DELETE removes
    ResponseEntity<JsonNode> promoOk =
        restTemplate.exchange(
            "/api/v1/holds/" + holdToken + "/promo",
            HttpMethod.POST,
            new HttpEntity<>(Map.of("promoCode", "WELCOME10"), bearerHeaders(jwt)),
            JsonNode.class);
    assertThat(promoOk.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(promoOk.getBody().get("priceQuote").get("promoCode").asText())
        .isEqualTo("WELCOME10");
    assertThat(promoOk.getBody().get("priceQuote").get("discountMinorUnits").asLong())
        .isGreaterThan(0L);

    ResponseEntity<JsonNode> promoExpired =
        restTemplate.exchange(
            "/api/v1/holds/" + holdToken + "/promo",
            HttpMethod.POST,
            new HttpEntity<>(Map.of("promoCode", "EXPIRED20"), bearerHeaders(jwt)),
            JsonNode.class);
    assertThat(promoExpired.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    assertThat(promoExpired.getBody().get("errorCode").asText()).isEqualTo("PROMO_EXPIRED");

    ResponseEntity<JsonNode> promoRemoved =
        restTemplate.exchange(
            "/api/v1/holds/" + holdToken + "/promo",
            HttpMethod.DELETE,
            new HttpEntity<>(bearerHeaders(jwt)),
            JsonNode.class);
    assertThat(promoRemoved.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(promoRemoved.getBody().get("priceQuote").get("discountMinorUnits").asLong())
        .isZero();

    // 6. Rate limiter triggers 429 + Retry-After after 20 queue-join bursts
    int rateLimitedCount = 0;
    for (int i = 0; i < 22; i++) {
      ResponseEntity<JsonNode> burst =
          restTemplate.exchange(
              "/api/v1/showtimes/" + showtimeId + "/queue/join",
              HttpMethod.POST,
              new HttpEntity<>(bearerHeaders(jwt)),
              JsonNode.class);
      if (burst.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS) {
        assertThat(burst.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isNotBlank();
        rateLimitedCount++;
        break;
      }
    }
    assertThat(rateLimitedCount).isEqualTo(1);
  }

  private static HttpHeaders bearerHeaders(String jwt) {
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(jwt);
    headers.setContentType(MediaType.APPLICATION_JSON);
    return headers;
  }
}
