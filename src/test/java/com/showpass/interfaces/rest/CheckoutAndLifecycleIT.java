package com.showpass.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.TokenSigner;
import com.showpass.support.SharedTestContainers;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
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
class CheckoutAndLifecycleIT {

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    SharedTestContainers.registerProperties(registry);
  }

  @LocalServerPort private int port;
  @Autowired private TestRestTemplate restTemplate;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private TokenSigner tokenSigner;

  @Test
  void endToEndCheckoutPaymentRetryQrPdfTransferResaleAndCancellationRefund() throws Exception {
    UUID showtimeId =
        jdbc.queryForObject(
            """
            SELECT st.id
            FROM showtimes st
            JOIN events e ON e.id = st.event_id
            WHERE st.status = 'ON_SALE'
              AND e.is_high_demand = FALSE
              AND EXISTS (
                  SELECT 1 FROM show_seats ss
                  WHERE ss.showtime_id = st.id AND ss.status = 'AVAILABLE'
              )
            LIMIT 1
            """,
            UUID.class);
    UUID eventId =
        jdbc.queryForObject("SELECT event_id FROM showtimes WHERE id = ?", UUID.class, showtimeId);
    List<UUID> seats =
        jdbc.queryForList(
            "SELECT seat_id FROM show_seats WHERE showtime_id = ? AND status = 'AVAILABLE' LIMIT 2",
            UUID.class,
            showtimeId);

    String buyer1Jwt = createUserJwt("buyer1");
    String buyer2Jwt = createUserJwt("buyer2");
    String buyer3Jwt = createUserJwt("buyer3");
    String organizerJwt = createOrganizerJwt();

    // 1. Hold 2 seats
    HttpHeaders h1 = bearer(buyer1Jwt);
    h1.set("Idempotency-Key", "p4-hold-" + UUID.randomUUID());
    ResponseEntity<JsonNode> holdRes =
        restTemplate.exchange(
            "/api/v1/showtimes/" + showtimeId + "/holds",
            HttpMethod.POST,
            new HttpEntity<>(Map.of("mode", "MANUAL", "seatIds", seats), h1),
            JsonNode.class);
    assertThat(holdRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    String holdToken = holdRes.getBody().get("holdToken").asText();

    // 2. Create idempotent order
    HttpHeaders orderHeaders = bearer(buyer1Jwt);
    String orderIdem = "p4-ord-" + UUID.randomUUID();
    orderHeaders.set("Idempotency-Key", orderIdem);
    Map<String, Object> orderReq =
        Map.of(
            "holdToken",
            holdToken,
            "contactEmail",
            "buyer1@showpass.dev",
            "contactPhone",
            "9876543210",
            "acceptTerms",
            true);
    ResponseEntity<JsonNode> orderRes =
        restTemplate.exchange(
            "/api/v1/orders",
            HttpMethod.POST,
            new HttpEntity<>(orderReq, orderHeaders),
            JsonNode.class);
    assertThat(orderRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    UUID orderId = UUID.fromString(orderRes.getBody().get("id").asText());

    // Idempotent replay returns same orderId
    ResponseEntity<JsonNode> orderReplay =
        restTemplate.exchange(
            "/api/v1/orders",
            HttpMethod.POST,
            new HttpEntity<>(orderReq, orderHeaders),
            JsonNode.class);
    assertThat(orderReplay.getBody().get("id").asText()).isEqualTo(orderId.toString());

    // 3. Payment failure returns 402, then retry succeeds -> CONFIRMED + 2 tickets
    ResponseEntity<JsonNode> payFail =
        restTemplate.exchange(
            "/api/v1/orders/" + orderId + "/pay",
            HttpMethod.POST,
            new HttpEntity<>(Map.of("simulatedOutcome", "FAILED"), bearer(buyer1Jwt)),
            JsonNode.class);
    assertThat(payFail.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);

    ResponseEntity<JsonNode> payOk =
        restTemplate.exchange(
            "/api/v1/orders/" + orderId + "/pay",
            HttpMethod.POST,
            new HttpEntity<>(Map.of("simulatedOutcome", "SUCCEEDED"), bearer(buyer1Jwt)),
            JsonNode.class);
    assertThat(payOk.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(payOk.getBody().get("status").asText()).isEqualTo("CONFIRMED");
    assertThat(payOk.getBody().get("tickets").size()).isEqualTo(2);

    UUID ticket1Id = UUID.fromString(payOk.getBody().get("tickets").get(0).get("id").asText());
    UUID ticket2Id = UUID.fromString(payOk.getBody().get("tickets").get(1).get("id").asText());
    long faceValue = payOk.getBody().get("tickets").get(0).get("faceValueMinorUnits").asLong();

    // 4. Rotating QR & PDF pass
    ResponseEntity<JsonNode> qrRes =
        restTemplate.exchange(
            "/api/v1/tickets/" + ticket1Id + "/qr",
            HttpMethod.GET,
            new HttpEntity<>(bearer(buyer1Jwt)),
            JsonNode.class);
    assertThat(qrRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(qrRes.getBody().get("qrPayload").asText()).startsWith("SP1.");

    ResponseEntity<byte[]> pdfRes =
        restTemplate.exchange(
            "/api/v1/tickets/" + ticket1Id + "/pdf",
            HttpMethod.GET,
            new HttpEntity<>(bearer(buyer1Jwt)),
            byte[].class);
    assertThat(pdfRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(new String(pdfRes.getBody(), 0, 4)).isEqualTo("%PDF");

    // 5. Verified Transfer ticket1 -> buyer2
    ResponseEntity<JsonNode> trInit =
        restTemplate.exchange(
            "/api/v1/tickets/" + ticket1Id + "/transfer",
            HttpMethod.POST,
            new HttpEntity<>(Map.of("recipientEmail", "buyer2@showpass.dev"), bearer(buyer1Jwt)),
            JsonNode.class);
    assertThat(trInit.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    String trToken = trInit.getBody().get("transferToken").asText();

    ResponseEntity<JsonNode> trAccept =
        restTemplate.exchange(
            "/api/v1/transfers/" + trToken + "/accept",
            HttpMethod.POST,
            new HttpEntity<>(bearer(buyer2Jwt)),
            JsonNode.class);
    assertThat(trAccept.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(trAccept.getBody().get("ownerUserId").asText()).isNotBlank();

    // 6. Capped Resale: >110% rejected, <=110% listed & purchased by buyer3
    ResponseEntity<JsonNode> scalperRes =
        restTemplate.exchange(
            "/api/v1/resale/listings",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("ticketId", ticket2Id, "askingPriceMinorUnits", faceValue * 2),
                bearer(buyer1Jwt)),
            JsonNode.class);
    assertThat(scalperRes.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);

    ResponseEntity<JsonNode> resaleOk =
        restTemplate.exchange(
            "/api/v1/resale/listings",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("ticketId", ticket2Id, "askingPriceMinorUnits", faceValue),
                bearer(buyer1Jwt)),
            JsonNode.class);
    assertThat(resaleOk.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    UUID listingId = UUID.fromString(resaleOk.getBody().get("id").asText());

    HttpHeaders buyHeaders = bearer(buyer3Jwt);
    buyHeaders.set("Idempotency-Key", "resale-buy-" + UUID.randomUUID());
    ResponseEntity<JsonNode> buyRes =
        restTemplate.exchange(
            "/api/v1/resale/listings/" + listingId + "/purchase",
            HttpMethod.POST,
            new HttpEntity<>(buyHeaders),
            JsonNode.class);
    assertThat(buyRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(buyRes.getBody().get("status").asText()).isEqualTo("ACTIVE");

    // 7. Cancel event -> triggers refund job -> order REFUNDED
    HttpRequest patchReq =
        HttpRequest.newBuilder()
            .uri(
                URI.create(
                    "http://localhost:" + port + "/api/v1/organizer/events/" + eventId + "/status"))
            .header("Authorization", "Bearer " + organizerJwt)
            .header("Content-Type", "application/json")
            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"status\":\"CANCELLED\"}"))
            .build();
    HttpResponse<String> cancelRes =
        HttpClient.newHttpClient().send(patchReq, HttpResponse.BodyHandlers.ofString());
    assertThat(cancelRes.statusCode()).isEqualTo(204);

    // Wait briefly for JobRunr/sync refund to complete
    OrderStatusCheck:
    for (int i = 0; i < 20; i++) {
      ResponseEntity<JsonNode> orderAfter =
          restTemplate.exchange(
              "/api/v1/orders/" + orderId,
              HttpMethod.GET,
              new HttpEntity<>(bearer(buyer1Jwt)),
              JsonNode.class);
      if ("REFUNDED".equals(orderAfter.getBody().get("status").asText())) {
        break OrderStatusCheck;
      }
      try {
        Thread.sleep(250);
      } catch (InterruptedException ignored) {
      }
    }
    ResponseEntity<JsonNode> finalOrder =
        restTemplate.exchange(
            "/api/v1/orders/" + orderId,
            HttpMethod.GET,
            new HttpEntity<>(bearer(buyer1Jwt)),
            JsonNode.class);
    assertThat(finalOrder.getBody().get("status").asText()).isEqualTo("REFUNDED");

    // Restore event/showtime status so sibling ITs remain unaffected
    jdbc.update("UPDATE events SET status = 'ON_SALE' WHERE id = ?", eventId);
    jdbc.update("UPDATE showtimes SET status = 'ON_SALE' WHERE event_id = ?", eventId);
  }

  private String createUserJwt(String prefix) {
    UUID uid = UUID.randomUUID();
    String email = prefix + "." + uid + "@test.showpass.dev";
    jdbc.update(
        "INSERT INTO users (id, full_name, email, role) VALUES (?, ?, ?, 'USER')",
        uid,
        prefix,
        email);
    return tokenSigner.issueAccessToken(new AuthenticatedPrincipal(uid, email, Role.USER)).token();
  }

  private String createOrganizerJwt() {
    UUID uid = UUID.randomUUID();
    String email = "org." + uid + "@test.showpass.dev";
    jdbc.update(
        "INSERT INTO users (id, full_name, email, role) VALUES (?, 'Org', ?, 'ORGANIZER')",
        uid,
        email);
    return tokenSigner
        .issueAccessToken(new AuthenticatedPrincipal(uid, email, Role.ORGANIZER))
        .token();
  }

  private static HttpHeaders bearer(String jwt) {
    HttpHeaders h = new HttpHeaders();
    h.setBearerAuth(jwt);
    h.setContentType(MediaType.APPLICATION_JSON);
    return h;
  }
}
