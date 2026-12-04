package com.showpass.infrastructure.persistence.jdbc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.domain.port.NotificationOutboxPort;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC transactional outbox adapter for email notifications with dead-letter support. */
@Repository
public class JdbcNotificationOutboxAdapter implements NotificationOutboxPort {

  private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

  private final NamedParameterJdbcTemplate jdbc;
  private final ObjectMapper objectMapper;

  public JdbcNotificationOutboxAdapter(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
  }

  @Override
  public UUID enqueue(
      UUID userId,
      String recipientEmail,
      String eventType,
      String subject,
      Map<String, Object> payload) {
    String json;
    try {
      json = objectMapper.writeValueAsString(payload);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Failed to serialize notification payload", ex);
    }
    return jdbc.queryForObject(
        """
        INSERT INTO notification_outbox (user_id, recipient_email, event_type, subject, payload, status)
        VALUES (:userId, :email, :eventType, :subject, CAST(:payload AS jsonb), 'PENDING')
        RETURNING id
        """,
        new MapSqlParameterSource()
            .addValue("userId", userId)
            .addValue("email", recipientEmail)
            .addValue("eventType", eventType)
            .addValue("subject", subject)
            .addValue("payload", json),
        UUID.class);
  }

  @Override
  public List<NotificationOutboxItem> claimDuePending(Instant now, int batchSize) {
    return jdbc.query(
        """
        SELECT id, user_id, recipient_email, event_type, subject, payload::text AS payload_json, attempts, max_attempts
        FROM notification_outbox
        WHERE status = 'PENDING' AND next_attempt_at <= :now
        ORDER BY created_at ASC
        LIMIT :limit
        FOR UPDATE SKIP LOCKED
        """,
        new MapSqlParameterSource()
            .addValue("now", Timestamp.from(now))
            .addValue("limit", batchSize),
        (rs, rowNum) -> {
          Map<String, Object> payloadMap;
          try {
            payloadMap = objectMapper.readValue(rs.getString("payload_json"), MAP_TYPE);
          } catch (JsonProcessingException ex) {
            payloadMap = Map.of();
          }
          return new NotificationOutboxItem(
              rs.getObject("id", UUID.class),
              rs.getObject("user_id", UUID.class),
              rs.getString("recipient_email"),
              rs.getString("event_type"),
              rs.getString("subject"),
              payloadMap,
              rs.getInt("attempts"),
              rs.getInt("max_attempts"));
        });
  }

  @Override
  public void markSent(UUID id, Instant sentAt) {
    jdbc.update(
        "UPDATE notification_outbox SET status = 'SENT', sent_at = :sentAt WHERE id = :id",
        new MapSqlParameterSource().addValue("id", id).addValue("sentAt", Timestamp.from(sentAt)));
  }

  @Override
  public void recordFailure(
      UUID id, int nextAttempts, boolean deadLetter, Instant nextAttemptAt, String error) {
    jdbc.update(
        """
        UPDATE notification_outbox
        SET attempts = :attempts,
            status = :status,
            next_attempt_at = :nextAttemptAt,
            last_error = :error
        WHERE id = :id
        """,
        new MapSqlParameterSource()
            .addValue("id", id)
            .addValue("attempts", nextAttempts)
            .addValue("status", deadLetter ? "DEAD_LETTER" : "PENDING")
            .addValue("nextAttemptAt", Timestamp.from(nextAttemptAt))
            .addValue("error", error));
  }
}
