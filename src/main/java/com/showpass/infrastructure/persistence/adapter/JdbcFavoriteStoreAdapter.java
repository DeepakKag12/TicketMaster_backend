package com.showpass.infrastructure.persistence.adapter;

import com.showpass.domain.model.CatalogModels.FavoriteEntry;
import com.showpass.domain.model.FavoriteTargetType;
import com.showpass.domain.port.FavoriteStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** JDBC adapter implementing polymorphic favorites and attraction/venue follows. */
@Component
public class JdbcFavoriteStoreAdapter implements FavoriteStore {

  private final NamedParameterJdbcTemplate jdbc;

  public JdbcFavoriteStoreAdapter(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean targetExists(FavoriteTargetType type, UUID targetId) {
    String sql =
        switch (type) {
          case EVENT -> "SELECT EXISTS(SELECT 1 FROM events WHERE id = :id)";
          case ATTRACTION -> "SELECT EXISTS(SELECT 1 FROM attractions WHERE id = :id)";
          case VENUE -> "SELECT EXISTS(SELECT 1 FROM venues WHERE id = :id)";
        };
    Boolean exists = jdbc.queryForObject(sql, Map.of("id", targetId), Boolean.class);
    return Boolean.TRUE.equals(exists);
  }

  @Override
  public void addFavorite(UUID userId, FavoriteTargetType type, UUID targetId, Instant now) {
    jdbc.update(
        """
        INSERT INTO favorites (id, user_id, target_type, target_id, created_at)
        VALUES (:id, :userId, :targetType, :targetId, :createdAt)
        ON CONFLICT (user_id, target_type, target_id) DO NOTHING
        """,
        new MapSqlParameterSource()
            .addValue("id", UUID.randomUUID())
            .addValue("userId", userId)
            .addValue("targetType", type.name())
            .addValue("targetId", targetId)
            .addValue("createdAt", Timestamp.from(now)));
  }

  @Override
  public void removeFavorite(UUID userId, FavoriteTargetType type, UUID targetId) {
    jdbc.update(
        """
        DELETE FROM favorites
        WHERE user_id = :userId AND target_type = :targetType AND target_id = :targetId
        """,
        Map.of(
            "userId", userId,
            "targetType", type.name(),
            "targetId", targetId));
  }

  @Override
  public long countFollowers(FavoriteTargetType type, UUID targetId) {
    Long count =
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM favorites WHERE target_type = :targetType AND target_id ="
                + " :targetId",
            Map.of("targetType", type.name(), "targetId", targetId),
            Long.class);
    return count == null ? 0L : count;
  }

  @Override
  public boolean isFavorited(UUID userId, FavoriteTargetType type, UUID targetId) {
    Boolean exists =
        jdbc.queryForObject(
            """
            SELECT EXISTS(
              SELECT 1 FROM favorites
              WHERE user_id = :userId AND target_type = :targetType AND target_id = :targetId
            )
            """,
            Map.of(
                "userId", userId,
                "targetType", type.name(),
                "targetId", targetId),
            Boolean.class);
    return Boolean.TRUE.equals(exists);
  }

  @Override
  public List<FavoriteEntry> listByUser(UUID userId, FavoriteTargetType optionalType) {
    return jdbc.query(
        """
        SELECT
          f.target_type,
          f.target_id,
          f.created_at,
          COALESCE(e.slug, a.slug, v.slug) AS slug,
          COALESCE(e.title, a.name, v.name) AS title,
          COALESCE(e.genre, a.primary_genre, c.name) AS subtitle,
          COALESCE(e.poster_url, a.image_url, NULL) AS image_url
        FROM favorites f
        LEFT JOIN events e ON f.target_type = 'EVENT' AND e.id = f.target_id
        LEFT JOIN attractions a ON f.target_type = 'ATTRACTION' AND a.id = f.target_id
        LEFT JOIN venues v ON f.target_type = 'VENUE' AND v.id = f.target_id
        LEFT JOIN cities c ON c.id = v.city_id
        WHERE f.user_id = :userId
          AND (CAST(:targetType AS TEXT) IS NULL OR f.target_type = CAST(:targetType AS TEXT))
          AND COALESCE(e.id, a.id, v.id) IS NOT NULL
        ORDER BY f.created_at DESC
        """,
        new MapSqlParameterSource()
            .addValue("userId", userId)
            .addValue("targetType", optionalType == null ? null : optionalType.name()),
        (rs, rowNum) ->
            new FavoriteEntry(
                FavoriteTargetType.valueOf(rs.getString("target_type")),
                UUID.fromString(rs.getString("target_id")),
                rs.getString("slug"),
                rs.getString("title"),
                rs.getString("subtitle"),
                rs.getString("image_url"),
                rs.getTimestamp("created_at").toInstant()));
  }
}
