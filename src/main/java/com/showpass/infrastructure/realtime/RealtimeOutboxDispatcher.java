package com.showpass.infrastructure.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.domain.model.SeatHoldModels.SeatDeltaBatch;
import com.showpass.domain.model.SeatHoldModels.SeatDeltaItem;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.RealtimePublisher;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Batches pending transactional realtime_outbox rows every 150ms per showtime and relays via Redis
 * Pub/Sub after DB commit.
 */
@Component
@ConditionalOnProperty(
    name = "showpass.seed.exit-after-run",
    havingValue = "false",
    matchIfMissing = true)
public class RealtimeOutboxDispatcher {

  private static final Logger log = LoggerFactory.getLogger(RealtimeOutboxDispatcher.class);
  private static final TypeReference<List<SeatDeltaItem>> ITEMS_TYPE = new TypeReference<>() {};

  private record OutboxRow(UUID id, UUID showtimeId, long showVersion, String payloadJson) {}

  private final NamedParameterJdbcTemplate jdbc;
  private final TransactionTemplate transactionTemplate;
  private final RealtimePublisher realtimePublisher;
  private final ObjectMapper objectMapper;
  private final Clock clock;

  public RealtimeOutboxDispatcher(
      NamedParameterJdbcTemplate jdbc,
      TransactionTemplate transactionTemplate,
      RealtimePublisher realtimePublisher,
      ObjectMapper objectMapper,
      Clock clock) {
    this.jdbc = jdbc;
    this.transactionTemplate = transactionTemplate;
    this.realtimePublisher = realtimePublisher;
    this.objectMapper = objectMapper;
    this.clock = clock;
  }

  @Scheduled(fixedDelay = 150)
  public void flushPendingDeltas() {
    List<SeatDeltaBatch> batches =
        transactionTemplate.execute(
            status -> {
              List<OutboxRow> rows =
                  jdbc.query(
                      """
                      SELECT id, showtime_id, show_version, payload::text AS payload_json
                      FROM realtime_outbox
                      WHERE status = 'PENDING'
                      ORDER BY show_version ASC, created_at ASC
                      LIMIT 500
                      FOR UPDATE SKIP LOCKED
                      """,
                      Map.of(),
                      (rs, rowNum) ->
                          new OutboxRow(
                              rs.getObject("id", UUID.class),
                              rs.getObject("showtime_id", UUID.class),
                              rs.getLong("show_version"),
                              rs.getString("payload_json")));

              if (rows.isEmpty()) {
                return List.of();
              }

              List<UUID> ids = rows.stream().map(OutboxRow::id).toList();
              Instant now = clock.now();
              jdbc.update(
                  """
                  UPDATE realtime_outbox
                  SET status = 'PUBLISHED', published_at = :now
                  WHERE id IN (:ids)
                  """,
                  new MapSqlParameterSource()
                      .addValue("ids", ids)
                      .addValue("now", Timestamp.from(now)));

              Map<UUID, List<OutboxRow>> byShowtime = new LinkedHashMap<>();
              for (OutboxRow row : rows) {
                byShowtime.computeIfAbsent(row.showtimeId(), k -> new ArrayList<>()).add(row);
              }

              List<SeatDeltaBatch> built = new ArrayList<>(byShowtime.size());
              for (var entry : byShowtime.entrySet()) {
                List<OutboxRow> group = entry.getValue();
                long minVer = group.stream().mapToLong(OutboxRow::showVersion).min().orElse(1L);
                long maxVer = group.stream().mapToLong(OutboxRow::showVersion).max().orElse(minVer);
                List<SeatDeltaItem> merged = new ArrayList<>();
                for (OutboxRow r : group) {
                  try {
                    merged.addAll(objectMapper.readValue(r.payloadJson(), ITEMS_TYPE));
                  } catch (JsonProcessingException ex) {
                    log.warn("Skipping invalid outbox payload id={}: {}", r.id(), ex.getMessage());
                  }
                }
                if (!merged.isEmpty()) {
                  built.add(new SeatDeltaBatch(entry.getKey(), minVer, maxVer, merged));
                }
              }

              if (!built.isEmpty() && TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                      @Override
                      public void afterCommit() {
                        built.forEach(realtimePublisher::publishSeatDelta);
                      }
                    });
              }
              return built;
            });

    if (batches != null
        && !batches.isEmpty()
        && !TransactionSynchronizationManager.isSynchronizationActive()) {
      batches.forEach(realtimePublisher::publishSeatDelta);
    }
  }
}
