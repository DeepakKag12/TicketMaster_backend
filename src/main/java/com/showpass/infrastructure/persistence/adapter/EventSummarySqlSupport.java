package com.showpass.infrastructure.persistence.adapter;

import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.EventCategory;
import com.showpass.domain.model.EventStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/** Shared SQL projection and RowMapper for EventSummary across catalog and search queries. */
public final class EventSummarySqlSupport {

  public static final String EVENT_SUMMARY_FROM_CTE =
      """
      WITH event_stats AS (
        SELECT
          e.id,
          e.title,
          e.slug,
          e.category,
          e.genre,
          e.language,
          e.poster_url,
          e.banner_url,
          e.status,
          e.is_high_demand,
          e.popularity_score,
          MIN(s.start_time) AS next_showtime_start,
          (ARRAY_AGG(v.name ORDER BY s.start_time ASC))[1] AS primary_venue_name,
          (ARRAY_AGG(c.name ORDER BY s.start_time ASC))[1] AS primary_city_name,
          (ARRAY_AGG(c.slug ORDER BY s.start_time ASC))[1] AS primary_city_slug,
          MIN(vs.base_price_minor_units) AS min_price_minor_units,
          COALESCE(MIN(vs.currency), 'INR') AS currency
        FROM events e
        LEFT JOIN showtimes s ON s.event_id = e.id AND s.start_time >= NOW() - INTERVAL '2 hours'
        LEFT JOIN venues v ON v.id = s.venue_id
        LEFT JOIN cities c ON c.id = v.city_id
        LEFT JOIN venue_sections vs ON vs.venue_id = v.id
        GROUP BY e.id
      )
      """;

  private EventSummarySqlSupport() {}

  public static EventSummary mapRow(ResultSet rs, int rowNum) throws SQLException {
    Timestamp nextStart = rs.getTimestamp("next_showtime_start");
    Instant nextInstant = nextStart == null ? null : nextStart.toInstant();
    long minPriceRaw = rs.getLong("min_price_minor_units");
    Long minPrice = rs.wasNull() ? null : minPriceRaw;

    return new EventSummary(
        UUID.fromString(rs.getString("id")),
        rs.getString("title"),
        rs.getString("slug"),
        EventCategory.valueOf(rs.getString("category")),
        rs.getString("genre"),
        rs.getString("language"),
        rs.getString("poster_url"),
        rs.getString("banner_url"),
        EventStatus.valueOf(rs.getString("status")),
        rs.getBoolean("is_high_demand"),
        rs.getInt("popularity_score"),
        nextInstant,
        rs.getString("primary_venue_name"),
        rs.getString("primary_city_name"),
        rs.getString("primary_city_slug"),
        minPrice,
        rs.getString("currency"));
  }
}
