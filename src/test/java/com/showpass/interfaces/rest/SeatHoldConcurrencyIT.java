package com.showpass.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.showpass.application.usecase.seatmap.ExpireHoldsUseCase;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.Role;
import com.showpass.domain.model.SeatHoldModels.SeatDeltaBatch;
import com.showpass.domain.port.TokenSigner;
import com.showpass.infrastructure.realtime.RealtimeOutboxDispatcher;
import com.showpass.infrastructure.redis.RedisSeatLockManager;
import com.showpass.support.SharedTestContainers;
import java.lang.reflect.Type;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.springframework.web.socket.sockjs.client.SockJsClient;
import org.springframework.web.socket.sockjs.client.WebSocketTransport;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"test", "seed"})
class SeatHoldConcurrencyIT {

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    SharedTestContainers.registerProperties(registry);
  }

  @LocalServerPort private int port;
  @Autowired private TestRestTemplate restTemplate;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private StringRedisTemplate redisTemplate;
  @Autowired private TokenSigner tokenSigner;
  @Autowired private ExpireHoldsUseCase expireHoldsUseCase;
  @Autowired private RealtimeOutboxDispatcher outboxDispatcher;

  @Test
  void concurrentThreadsRaceForSameSeatExactlyOneWinsEvenWithRedisFlushed() throws Exception {
    UUID showtimeId = findAnyOnSaleShowtimeWithAvailableSeats();
    List<UUID> twoSeats = findAvailableSeats(showtimeId, 2);
    UUID hotSeatA = twoSeats.get(0);
    UUID hotSeatB = twoSeats.get(1);

    // Phase A: 60 threads race for hotSeatA with Redis gate active
    RaceOutcome runWithRedis = runContentionRace(showtimeId, hotSeatA, 60, false);
    assertThat(runWithRedis.wins()).isEqualTo(1);
    assertThat(runWithRedis.conflicts()).isEqualTo(59);

    // Phase B: Flush Redis completely, then 60 threads race for hotSeatB while Redis is flushed
    RaceOutcome runWithFlushedRedis = runContentionRace(showtimeId, hotSeatB, 60, true);
    assertThat(runWithFlushedRedis.wins()).isEqualTo(1);
    assertThat(runWithFlushedRedis.conflicts()).isEqualTo(59);
  }

  @Test
  void lastNGeneralAdmissionTicketsNeverOversellUnderConcurrency() throws Exception {
    Map<String, Object> gaTarget =
        jdbc.queryForMap(
            """
            SELECT ga.showtime_id, ga.section_id, ga.capacity
            FROM showtime_ga_inventory ga
            JOIN showtimes st ON st.id = ga.showtime_id
            JOIN events e ON e.id = st.event_id
            WHERE st.status = 'ON_SALE'
              AND e.is_high_demand = FALSE
            LIMIT 1
            """);
    UUID showtimeId = (UUID) gaTarget.get("showtime_id");
    UUID sectionId = (UUID) gaTarget.get("section_id");
    int capacity = ((Number) gaTarget.get("capacity")).intValue();

    // Leave strictly 5 GA spots open
    jdbc.update(
        "UPDATE showtime_ga_inventory SET sold_or_held = ? WHERE showtime_id = ? AND section_id = ?",
        capacity - 5,
        showtimeId,
        sectionId);

    int threads = 30;
    List<String> tokens = createEphemeralUsersAndJwts(threads, "ga");
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch ready = new CountDownLatch(threads);
    CountDownLatch go = new CountDownLatch(1);
    AtomicInteger wins = new AtomicInteger();
    AtomicInteger conflicts = new AtomicInteger();

    for (int i = 0; i < threads; i++) {
      final String jwt = tokens.get(i);
      pool.submit(
          () -> {
            ready.countDown();
            try {
              go.await();
              ResponseEntity<JsonNode> resp =
                  postHold(
                      showtimeId,
                      jwt,
                      "ga-race-" + UUID.randomUUID(),
                      Map.of("mode", "GENERAL_ADMISSION", "sectionId", sectionId, "quantity", 2));
              if (resp.getStatusCode() == HttpStatus.CREATED) {
                wins.incrementAndGet();
              } else if (resp.getStatusCode() == HttpStatus.CONFLICT) {
                conflicts.incrementAndGet();
              }
            } catch (InterruptedException ignored) {
              Thread.currentThread().interrupt();
            }
          });
    }

    ready.await(10, TimeUnit.SECONDS);
    go.countDown();
    pool.shutdown();
    assertThat(pool.awaitTermination(20, TimeUnit.SECONDS)).isTrue();

    // 2 tickets per winning user out of 5 remaining -> at most 2 winners (4 tickets), 28 conflicts
    assertThat(wins.get()).isEqualTo(2);
    assertThat(conflicts.get()).isEqualTo(28);

    Integer soldOrHeld =
        jdbc.queryForObject(
            "SELECT sold_or_held FROM showtime_ga_inventory WHERE showtime_id = ? AND section_id = ?",
            Integer.class,
            showtimeId,
            sectionId);
    assertThat(soldOrHeld).isEqualTo(capacity - 1);
  }

  @Test
  void idempotencyReplayExpiryJobAndTwoStompClientsWorkEndToEnd() throws Exception {
    UUID showtimeId = findAnyOnSaleShowtimeWithAvailableSeats();
    List<UUID> seats = findAvailableSeats(showtimeId, 3);
    UUID seat1 = seats.get(0);
    UUID seat2 = seats.get(1);
    String jwt = createEphemeralUsersAndJwts(1, "stomp").get(0);

    // Connect two independent STOMP clients to /ws
    CompletableFuture<SeatDeltaBatch> client1Lock = new CompletableFuture<>();
    CompletableFuture<SeatDeltaBatch> client2Lock = new CompletableFuture<>();
    CompletableFuture<SeatDeltaBatch> client1Release = new CompletableFuture<>();
    CompletableFuture<SeatDeltaBatch> client2Release = new CompletableFuture<>();

    StompSession s1 = connectAndSubscribe(showtimeId, seat1, client1Lock, client1Release);
    StompSession s2 = connectAndSubscribe(showtimeId, seat1, client2Lock, client2Release);

    try {
      String idemKey = "idem-" + UUID.randomUUID();
      Map<String, Object> payload1 = Map.of("mode", "MANUAL", "seatIds", List.of(seat1));

      // 1. First hold acquire -> 201
      ResponseEntity<JsonNode> first = postHold(showtimeId, jwt, idemKey, payload1);
      assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
      String holdToken = first.getBody().get("holdToken").asText();

      // 2. Idempotent replay with same key + body -> returns same holdToken
      ResponseEntity<JsonNode> replay = postHold(showtimeId, jwt, idemKey, payload1);
      assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
      assertThat(replay.getBody().get("holdToken").asText()).isEqualTo(holdToken);

      // 3. Same Idempotency-Key with different payload -> 422 IDEMPOTENCY_CONFLICT
      ResponseEntity<JsonNode> mismatch =
          postHold(showtimeId, jwt, idemKey, Map.of("mode", "MANUAL", "seatIds", List.of(seat2)));
      assertThat(mismatch.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);

      // Verify both STOMP clients receive SEAT_LOCKED delta
      outboxDispatcher.flushPendingDeltas();
      SeatDeltaBatch b1 = client1Lock.get(5, TimeUnit.SECONDS);
      SeatDeltaBatch b2 = client2Lock.get(5, TimeUnit.SECONDS);
      assertThat(b1.showtimeId()).isEqualTo(showtimeId);
      assertThat(b2.events().stream().anyMatch(e -> seat1.equals(e.seatId()))).isTrue();

      // Verify GET /holds/{holdToken} survives reload
      HttpHeaders authHeaders = new HttpHeaders();
      authHeaders.setBearerAuth(jwt);
      ResponseEntity<JsonNode> fetched =
          restTemplate.exchange(
              "/api/v1/holds/" + holdToken,
              HttpMethod.GET,
              new HttpEntity<>(authHeaders),
              JsonNode.class);
      assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
      assertThat(fetched.getBody().get("holdToken").asText()).isEqualTo(holdToken);

      // Backdate expires_at to test authoritative PostgreSQL expiry job + Redis lock cleanup
      jdbc.update(
          "UPDATE seat_holds SET expires_at = ? WHERE hold_token = ?",
          Timestamp.from(Instant.now().minusSeconds(10)),
          holdToken);
      jdbc.update(
          "UPDATE show_seats SET locked_until = ? WHERE showtime_id = ? AND seat_id = ?",
          Timestamp.from(Instant.now().minusSeconds(10)),
          showtimeId,
          seat1);

      int expiredCount = expireHoldsUseCase.execute();
      assertThat(expiredCount).isGreaterThanOrEqualTo(1);
      assertThat(redisTemplate.hasKey(RedisSeatLockManager.keyFor(showtimeId, seat1))).isFalse();

      // Verify both STOMP clients receive SEAT_RELEASED delta after expiry
      outboxDispatcher.flushPendingDeltas();
      SeatDeltaBatch r1 = client1Release.get(5, TimeUnit.SECONDS);
      SeatDeltaBatch r2 = client2Release.get(5, TimeUnit.SECONDS);
      assertThat(r1.events().stream().anyMatch(e -> seat1.equals(e.seatId()))).isTrue();
      assertThat(r2.events().stream().anyMatch(e -> seat1.equals(e.seatId()))).isTrue();

      // GET expired hold returns 410 GONE
      ResponseEntity<JsonNode> afterExpiry =
          restTemplate.exchange(
              "/api/v1/holds/" + holdToken,
              HttpMethod.GET,
              new HttpEntity<>(authHeaders),
              JsonNode.class);
      assertThat(afterExpiry.getStatusCode()).isEqualTo(HttpStatus.GONE);
    } finally {
      s1.disconnect();
      s2.disconnect();
    }
  }

  private record RaceOutcome(int wins, int conflicts) {}

  private RaceOutcome runContentionRace(
      UUID showtimeId, UUID seatId, int threads, boolean flushRedis) throws Exception {
    List<String> tokens = createEphemeralUsersAndJwts(threads, flushRedis ? "flush" : "redis");
    if (flushRedis) {
      redisTemplate.getConnectionFactory().getConnection().serverCommands().flushAll();
    }

    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch ready = new CountDownLatch(threads);
    CountDownLatch go = new CountDownLatch(1);
    AtomicInteger wins = new AtomicInteger();
    AtomicInteger conflicts = new AtomicInteger();

    for (int i = 0; i < threads; i++) {
      final String jwt = tokens.get(i);
      pool.submit(
          () -> {
            ready.countDown();
            try {
              go.await();
              if (flushRedis) {
                redisTemplate.getConnectionFactory().getConnection().serverCommands().flushAll();
              }
              ResponseEntity<JsonNode> resp =
                  postHold(
                      showtimeId,
                      jwt,
                      "race-" + UUID.randomUUID(),
                      Map.of("mode", "MANUAL", "seatIds", List.of(seatId)));
              if (resp.getStatusCode() == HttpStatus.CREATED) {
                wins.incrementAndGet();
              } else if (resp.getStatusCode() == HttpStatus.CONFLICT) {
                conflicts.incrementAndGet();
              }
            } catch (InterruptedException ignored) {
              Thread.currentThread().interrupt();
            }
          });
    }

    ready.await(10, TimeUnit.SECONDS);
    go.countDown();
    pool.shutdown();
    assertThat(pool.awaitTermination(20, TimeUnit.SECONDS)).isTrue();
    return new RaceOutcome(wins.get(), conflicts.get());
  }

  private ResponseEntity<JsonNode> postHold(
      UUID showtimeId, String jwt, String idemKey, Map<String, Object> body) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.setBearerAuth(jwt);
    headers.set("Idempotency-Key", idemKey);
    return restTemplate.postForEntity(
        "/api/v1/showtimes/" + showtimeId + "/holds",
        new HttpEntity<>(body, headers),
        JsonNode.class);
  }

  private UUID findAnyOnSaleShowtimeWithAvailableSeats() {
    return jdbc.queryForObject(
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
  }

  private List<UUID> findAvailableSeats(UUID showtimeId, int count) {
    return jdbc.queryForList(
        """
        SELECT seat_id
        FROM show_seats
        WHERE showtime_id = ? AND status = 'AVAILABLE'
        LIMIT ?
        """,
        UUID.class,
        showtimeId,
        count);
  }

  private List<String> createEphemeralUsersAndJwts(int count, String prefix) {
    List<String> jwts = new ArrayList<>(count);
    for (int i = 0; i < count; i++) {
      UUID uid = UUID.randomUUID();
      String email = prefix + "." + i + "." + uid + "@test.showpass.dev";
      jdbc.update(
          "INSERT INTO users (id, full_name, email, role) VALUES (?, ?, ?, 'USER')",
          uid,
          "Fan " + i,
          email);
      jwts.add(
          tokenSigner.issueAccessToken(new AuthenticatedPrincipal(uid, email, Role.USER)).token());
    }
    return jwts;
  }

  private StompSession connectAndSubscribe(
      UUID showtimeId,
      UUID targetSeatId,
      CompletableFuture<SeatDeltaBatch> onLock,
      CompletableFuture<SeatDeltaBatch> onRelease)
      throws Exception {
    SockJsClient sockJs =
        new SockJsClient(List.of(new WebSocketTransport(new StandardWebSocketClient())));
    WebSocketStompClient client = new WebSocketStompClient(sockJs);
    client.setMessageConverter(new MappingJackson2MessageConverter());

    StompSession session =
        client
            .connectAsync("ws://localhost:" + port + "/ws", new StompSessionHandlerAdapter() {})
            .get(5, TimeUnit.SECONDS);

    session.subscribe(
        "/topic/showtimes/" + showtimeId + "/seats",
        new StompFrameHandler() {
          @Override
          public Type getPayloadType(StompHeaders headers) {
            return SeatDeltaBatch.class;
          }

          @Override
          public void handleFrame(StompHeaders headers, Object payload) {
            if (payload instanceof SeatDeltaBatch batch) {
              for (var ev : batch.events()) {
                if (targetSeatId.equals(ev.seatId())) {
                  if (ev.publicStatus().name().equals("LOCKED")) {
                    onLock.complete(batch);
                  } else if (ev.publicStatus().name().equals("AVAILABLE")) {
                    onRelease.complete(batch);
                  }
                }
              }
            }
          }
        });
    return session;
  }
}
