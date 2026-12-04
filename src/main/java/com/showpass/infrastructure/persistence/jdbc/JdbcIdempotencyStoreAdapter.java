package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.model.SeatHoldModels.IdempotencySnapshot;
import com.showpass.domain.port.IdempotencyStore;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** PostgreSQL persistence adapter backing Idempotency-Key deduplication. */
@Repository
public class JdbcIdempotencyStoreAdapter implements IdempotencyStore {

  private final NamedParameterJdbcTemplate jdbc;

  public JdbcIdempotencyStoreAdapter(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<IdempotencySnapshot> find(String scopedKey) {
    List<IdempotencySnapshot> rows =
        jdbc.query(
            """
            SELECT idempotency_key, user_id, request_hash, response_status, response_body::text AS body_json
            FROM idempotency_records
            WHERE idempotency_key = :key
            """,
            Map.of("key", scopedKey),
            (rs, rowNum) ->
                new IdempotencySnapshot(
                    rs.getString("idempotency_key"),
                    rs.getObject("user_id", UUID.class),
                    rs.getString("request_hash"),
                    rs.getInt("response_status"),
                    rs.getString("body_json")));
    return rows.stream().findFirst();
  }

  @Override
  public void save(
      String scopedKey,
      UUID userId,
      String requestHash,
      int responseStatus,
      String responseBodyJson) {
    jdbc.update(
        """
        INSERT INTO idempotency_records (idempotency_key, user_id, request_hash, response_status, response_body)
        VALUES (:key, :userId, :requestHash, :status, CAST(:body AS jsonb))
        ON CONFLICT (idempotency_key) DO NOTHING
        """,
        new MapSqlParameterSource()
            .addValue("key", scopedKey)
            .addValue("userId", userId)
            .addValue("requestHash", requestHash)
            .addValue("status", responseStatus)
            .addValue("body", responseBodyJson));
  }
}
