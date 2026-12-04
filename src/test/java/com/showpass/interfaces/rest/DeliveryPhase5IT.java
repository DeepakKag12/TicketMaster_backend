package com.showpass.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.TokenSigner;
import com.showpass.support.SharedTestContainers;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"test", "seed"})
class DeliveryPhase5IT {

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    SharedTestContainers.registerProperties(registry);
  }

  @Autowired TestRestTemplate rest;
  @Autowired JdbcTemplate jdbc;
  @Autowired TokenSigner tokenSigner;

  @Test
  void organizerStudioPresaleGateScannerAndAdminAuditFlow() {
    UUID organizerId =
        jdbc.queryForObject(
            "SELECT id FROM users WHERE email = 'organizer@showpass.dev'", UUID.class);
    UUID scannerId =
        jdbc.queryForObject(
            "SELECT id FROM users WHERE email = 'scanner@showpass.dev'", UUID.class);
    UUID fanId =
        jdbc.queryForObject("SELECT id FROM users WHERE email = 'user@showpass.dev'", UUID.class);
    UUID adminId =
        jdbc.queryForObject("SELECT id FROM users WHERE email = 'admin@showpass.dev'", UUID.class);
    UUID mumbaiId = jdbc.queryForObject("SELECT id FROM cities WHERE slug = 'mumbai'", UUID.class);

    String orgToken = tokenFor(organizerId, "organizer@showpass.dev", Role.ORGANIZER);
    String scannerToken = tokenFor(scannerId, "scanner@showpass.dev", Role.SCANNER);
    String fanToken = tokenFor(fanId, "user@showpass.dev", Role.USER);
    String adminToken = tokenFor(adminId, "admin@showpass.dev", Role.ADMIN);

    // 1. Fan cannot access Organizer Studio or Admin Console
    ResponseEntity<JsonNode> fanToOrg =
        rest.exchange(
            "/api/v1/organizer/events",
            HttpMethod.GET,
            new HttpEntity<>(bearer(fanToken)),
            JsonNode.class);
    assertThat(fanToOrg.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    ResponseEntity<JsonNode> orgToAdmin =
        rest.exchange(
            "/api/v1/admin/overview",
            HttpMethod.GET,
            new HttpEntity<>(bearer(orgToken)),
            JsonNode.class);
    assertThat(orgToAdmin.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    // 2. Organizer uploads poster PNG via ImageStorage
    MultiValueMap<String, Object> multipart = new LinkedMultiValueMap<>();
    ByteArrayResource pngResource =
        new ByteArrayResource(new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}) {
          @Override
          public String getFilename() {
            return "tour-poster.png";
          }
        };
    HttpHeaders fileHeaders = new HttpHeaders();
    fileHeaders.setContentType(MediaType.IMAGE_PNG);
    multipart.add("file", new HttpEntity<>(pngResource, fileHeaders));
    HttpHeaders uploadHeaders = bearer(orgToken);
    uploadHeaders.setContentType(MediaType.MULTIPART_FORM_DATA);
    ResponseEntity<JsonNode> uploadRes =
        rest.exchange(
            "/api/v1/organizer/uploads/poster",
            HttpMethod.POST,
            new HttpEntity<>(multipart, uploadHeaders),
            JsonNode.class);
    assertThat(uploadRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    String posterUrl = uploadRes.getBody().get("url").asText();
    assertThat(posterUrl).startsWith("/api/v1/assets/posters/");

    // 3. Organizer creates a custom venue + event + showtime
    ResponseEntity<JsonNode> venueRes =
        rest.exchange(
            "/api/v1/organizer/venues",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "cityId",
                    mumbaiId,
                    "name",
                    "ShowPass Dome Phase5",
                    "address",
                    "BKC Grounds, Mumbai",
                    "latitude",
                    19.065,
                    "longitude",
                    72.868,
                    "sections",
                    List.of(
                        Map.of(
                            "name",
                            "Front Pit",
                            "kind",
                            "RESERVED",
                            "rows",
                            2,
                            "seatsPerRow",
                            4,
                            "gaCapacity",
                            0,
                            "defaultPriceMinor",
                            250000))),
                bearer(orgToken)),
            JsonNode.class);
    assertThat(venueRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    UUID venueId = UUID.fromString(venueRes.getBody().get("id").asText());

    Instant futureOnSale = Instant.now().plus(2, ChronoUnit.DAYS);
    ResponseEntity<JsonNode> eventRes =
        rest.exchange(
            "/api/v1/organizer/events",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "title",
                    "Phase 5 Presale Tour",
                    "description",
                    "Exclusive arena showcase with presale and gate verification.",
                    "category",
                    "CONCERTS",
                    "genre",
                    "Electronic",
                    "language",
                    "English",
                    "durationMins",
                    120,
                    "posterUrl",
                    posterUrl,
                    "highDemand",
                    false,
                    "ticketLimitPerOrder",
                    6,
                    "onSaleAt",
                    futureOnSale.toString()),
                bearer(orgToken)),
            JsonNode.class);
    assertThat(eventRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    UUID eventId = UUID.fromString(eventRes.getBody().get("id").asText());

    ResponseEntity<JsonNode> showtimeRes =
        rest.exchange(
            "/api/v1/organizer/events/" + eventId + "/showtimes",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "venueId",
                    venueId,
                    "startsAt",
                    Instant.now().plus(10, ChronoUnit.DAYS).toString(),
                    "basePriceMinor",
                    250000),
                bearer(orgToken)),
            JsonNode.class);
    assertThat(showtimeRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    UUID showtimeId = UUID.fromString(showtimeRes.getBody().get("id").asText());

    // 4. Create active Presale Stage with code FANCLUB50 and ticketLimitOverride=2
    ResponseEntity<JsonNode> presaleRes =
        rest.exchange(
            "/api/v1/organizer/events/" + eventId + "/presales",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "name",
                    "Fan Club Early Access",
                    "stageType",
                    "CODE",
                    "startsAt",
                    Instant.now().minus(1, ChronoUnit.HOURS).toString(),
                    "endsAt",
                    Instant.now().plus(12, ChronoUnit.HOURS).toString(),
                    "ticketLimitOverride",
                    2,
                    "codes",
                    List.of("FANCLUB50"),
                    "maxUsesPerCode",
                    50,
                    "perUserLimit",
                    2),
                bearer(orgToken)),
            JsonNode.class);
    assertThat(presaleRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);

    ResponseEntity<JsonNode> saleStatusRes =
        rest.getForEntity("/api/v1/events/" + eventId + "/sale-status", JsonNode.class);
    assertThat(saleStatusRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(saleStatusRes.getBody().get("state").asText()).isEqualTo("PRESALE_ACTIVE");

    // Pick first available seat from show_seats
    UUID seatId =
        jdbc.queryForObject(
            "SELECT seat_id FROM show_seats WHERE showtime_id = ? LIMIT 1", UUID.class, showtimeId);

    // Holding without presaleCode fails with 403 PRESALE_REQUIRED
    HttpHeaders holdNoCodeHeaders = bearer(fanToken);
    holdNoCodeHeaders.set("Idempotency-Key", "p5-no-code-" + UUID.randomUUID());
    ResponseEntity<JsonNode> holdNoCode =
        rest.exchange(
            "/api/v1/showtimes/" + showtimeId + "/holds",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("mode", "MANUAL", "seatIds", List.of(seatId)), holdNoCodeHeaders),
            JsonNode.class);
    assertThat(holdNoCode.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    // Holding with FANCLUB50 succeeds
    HttpHeaders holdWithCodeHeaders = bearer(fanToken);
    holdWithCodeHeaders.set("Idempotency-Key", "p5-with-code-" + UUID.randomUUID());
    ResponseEntity<JsonNode> holdOk =
        rest.exchange(
            "/api/v1/showtimes/" + showtimeId + "/holds",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("mode", "MANUAL", "seatIds", List.of(seatId), "presaleCode", "FANCLUB50"),
                holdWithCodeHeaders),
            JsonNode.class);
    assertThat(holdOk.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    String holdToken = holdOk.getBody().get("holdToken").asText();

    // 5. Fan creates order & pays
    HttpHeaders orderHeaders = bearer(fanToken);
    orderHeaders.set("Idempotency-Key", "p5-order-" + UUID.randomUUID());
    ResponseEntity<JsonNode> orderRes =
        rest.exchange(
            "/api/v1/orders",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of(
                    "holdToken",
                    holdToken,
                    "contactEmail",
                    "user@showpass.dev",
                    "contactPhone",
                    "+919876543210",
                    "acceptTerms",
                    true),
                orderHeaders),
            JsonNode.class);
    assertThat(orderRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    UUID orderId = UUID.fromString(orderRes.getBody().get("id").asText());

    HttpHeaders payHeaders = bearer(fanToken);
    payHeaders.set("Idempotency-Key", "p5-pay-" + UUID.randomUUID());
    ResponseEntity<JsonNode> payRes =
        rest.exchange(
            "/api/v1/orders/" + orderId + "/pay",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("paymentMethod", "CARD", "simulatedOutcome", "SUCCEEDED"), payHeaders),
            JsonNode.class);
    assertThat(payRes.getStatusCode()).isEqualTo(HttpStatus.OK);

    UUID ticketId =
        jdbc.queryForObject(
            "SELECT id FROM tickets WHERE order_id = ? LIMIT 1", UUID.class, orderId);

    ResponseEntity<JsonNode> qrRes =
        rest.exchange(
            "/api/v1/tickets/" + ticketId + "/qr",
            HttpMethod.GET,
            new HttpEntity<>(bearer(fanToken)),
            JsonNode.class);
    assertThat(qrRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    String qrPayload = qrRes.getBody().get("qrPayload").asText();

    // 6. Unassigned scanner is rejected, then Organizer assigns scanner@showpass.dev
    ResponseEntity<JsonNode> unassignedScan =
        rest.exchange(
            "/api/v1/gate/verify",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("showtimeId", showtimeId, "qrPayload", qrPayload), bearer(scannerToken)),
            JsonNode.class);
    assertThat(unassignedScan.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    ResponseEntity<JsonNode> assignRes =
        rest.exchange(
            "/api/v1/organizer/events/" + eventId + "/staff",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("email", "scanner@showpass.dev", "staffRole", "SCANNER"), bearer(orgToken)),
            JsonNode.class);
    assertThat(assignRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);

    // Assigned scanner verifies rotating QR -> VALID, second scan -> ALREADY_USED
    ResponseEntity<JsonNode> firstScan =
        rest.exchange(
            "/api/v1/gate/verify",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("showtimeId", showtimeId, "qrPayload", qrPayload), bearer(scannerToken)),
            JsonNode.class);
    assertThat(firstScan.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(firstScan.getBody().get("status").asText()).isEqualTo("VALID");

    ResponseEntity<JsonNode> secondScan =
        rest.exchange(
            "/api/v1/gate/verify",
            HttpMethod.POST,
            new HttpEntity<>(
                Map.of("showtimeId", showtimeId, "qrPayload", qrPayload), bearer(scannerToken)),
            JsonNode.class);
    assertThat(secondScan.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(secondScan.getBody().get("status").asText()).isEqualTo("ALREADY_USED");

    // Offline manifest & analytics & CSV export
    ResponseEntity<JsonNode> manifestRes =
        rest.exchange(
            "/api/v1/gate/events/" + eventId + "/manifest",
            HttpMethod.GET,
            new HttpEntity<>(bearer(scannerToken)),
            JsonNode.class);
    assertThat(manifestRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(manifestRes.getBody().get("tickets").size()).isGreaterThanOrEqualTo(1);

    ResponseEntity<JsonNode> analyticsRes =
        rest.exchange(
            "/api/v1/organizer/events/" + eventId + "/analytics",
            HttpMethod.GET,
            new HttpEntity<>(bearer(orgToken)),
            JsonNode.class);
    assertThat(analyticsRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(analyticsRes.getBody().get("ticketsSold").asLong()).isEqualTo(1L);
    assertThat(analyticsRes.getBody().get("checkedInCount").asLong()).isEqualTo(1L);

    ResponseEntity<String> csvRes =
        rest.exchange(
            "/api/v1/organizer/events/" + eventId + "/export.csv",
            HttpMethod.GET,
            new HttpEntity<>(bearer(orgToken)),
            String.class);
    assertThat(csvRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(csvRes.getBody()).contains("order_number,ticket_code");

    // 7. Admin overview, moderation, and audit logs
    ResponseEntity<JsonNode> adminOverview =
        rest.exchange(
            "/api/v1/admin/overview",
            HttpMethod.GET,
            new HttpEntity<>(bearer(adminToken)),
            JsonNode.class);
    assertThat(adminOverview.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(adminOverview.getBody().get("totalAuditLogs").asLong()).isGreaterThan(0L);

    ResponseEntity<JsonNode> auditRes =
        rest.exchange(
            "/api/v1/admin/audit-logs?action=GATE_CHECK_IN_VALID",
            HttpMethod.GET,
            new HttpEntity<>(bearer(adminToken)),
            JsonNode.class);
    assertThat(auditRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(auditRes.getBody().size()).isGreaterThanOrEqualTo(1);
  }

  private String tokenFor(UUID userId, String email, Role role) {
    return tokenSigner.issueAccessToken(new AuthenticatedPrincipal(userId, email, role)).token();
  }

  private HttpHeaders bearer(String token) {
    HttpHeaders h = new HttpHeaders();
    h.setBearerAuth(token);
    return h;
  }
}
