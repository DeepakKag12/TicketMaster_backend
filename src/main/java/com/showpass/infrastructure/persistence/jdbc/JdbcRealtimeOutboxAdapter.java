package com.showpass.infrastructure.persistence.jdbc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.domain.model.SeatHoldModels.OutboxEventType;
import com.showpass.domain.model.SeatHoldModels.SeatDeltaItem;
import com.showpass.domain.port.RealtimeOutboxWriter;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Inserts transactional delta records into realtime_outbox alongside seat mutations. */
@Repository
public class JdbcRealtimeOutboxAdapter implements RealtimeOutboxWriter {

  private final NamedParameterJdbcTemplate jdbc;
  private final ObjectMapper objectMapper;

  public JdbcRealtimeOutboxAdapter(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
  }

  @Override
  public void append(
      UUID showtimeId, long showVersion, OutboxEventType eventType, List<SeatDeltaItem> items) {
    if (items == null || items.isEmpty()) {
      return;
    }
    String json;
    try {
      json = objectMapper.writeValueAsString(items);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Failed serializing realtime outbox items", ex);
    }
    jdbc.update(
        """
        INSERT INTO realtime_outbox (showtime_id, show_version, event_type, payload, status)
        VALUES (:showtimeId, :showVersion, :eventType, CAST(:payload AS jsonb), 'PENDING')
        """,
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("showVersion", showVersion)
            .addValue("eventType", eventType.name())
            .addValue("payload", json));
  }
}
