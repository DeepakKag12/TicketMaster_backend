package com.showpass.infrastructure.persistence.adapter;

import static com.showpass.infrastructure.persistence.adapter.EventSummarySqlSupport.EVENT_SUMMARY_FROM_CTE;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.domain.model.CatalogModels.AttractionDetail;
import com.showpass.domain.model.CatalogModels.AttractionSummary;
import com.showpass.domain.model.CatalogModels.CityInfo;
import com.showpass.domain.model.CatalogModels.EventDetail;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.PriceRange;
import com.showpass.domain.model.CatalogModels.ShowtimeSlot;
import com.showpass.domain.model.CatalogModels.VenueDetail;
import com.showpass.domain.model.CatalogModels.VenueSectionSummary;
import com.showpass.domain.model.CatalogModels.VenueShowtimesGroup;
import com.showpass.domain.model.EventCategory;
import com.showpass.domain.model.EventStatus;
import com.showpass.domain.model.ShowtimeAvailability;
import com.showpass.domain.model.ShowtimeStatus;
import com.showpass.domain.port.CatalogReadPort;
import java.sql.Array;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** Native PostgreSQL adapter implementing CatalogReadPort for discovery feeds and detail pages. */
@Component
public class JdbcCatalogReadAdapter implements CatalogReadPort {

  private final NamedParameterJdbcTemplate jdbc;
  private final ObjectMapper objectMapper;

  public JdbcCatalogReadAdapter(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
  }

  @Override
  public List<CityInfo> listCities() {
    return jdbc.query(
        """
        SELECT id, name, slug, state, latitude, longitude, is_popular
        FROM cities
        ORDER BY display_order ASC, name ASC
        """,
        (rs, rowNum) ->
            new CityInfo(
                UUID.fromString(rs.getString("id")),
                rs.getString("name"),
                rs.getString("slug"),
                rs.getString("state"),
                rs.getDouble("latitude"),
                rs.getDouble("longitude"),
                rs.getBoolean("is_popular")));
  }

  @Override
  public Optional<CityInfo> findCityBySlug(String citySlug) {
    List<CityInfo> list =
        jdbc.query(
            """
            SELECT id, name, slug, state, latitude, longitude, is_popular
            FROM cities
            WHERE slug = :slug
            """,
            Map.of("slug", citySlug),
            (rs, rowNum) ->
                new CityInfo(
                    UUID.fromString(rs.getString("id")),
                    rs.getString("name"),
                    rs.getString("slug"),
                    rs.getString("state"),
                    rs.getDouble("latitude"),
                    rs.getDouble("longitude"),
                    rs.getBoolean("is_popular")));
    return list.stream().findFirst();
  }

  @Override
  public List<EventSummary> listHeroEvents(String citySlug, int limit) {
    String sql =
        EVENT_SUMMARY_FROM_CTE
            + """
            SELECT * FROM event_stats
            WHERE status IN ('ON_SALE', 'OFF_SALE')
              AND (CAST(:citySlug AS TEXT) IS NULL OR EXISTS (
                SELECT 1 FROM showtimes st
                JOIN venues vn ON vn.id = st.venue_id
                JOIN cities ct ON ct.id = vn.city_id
                WHERE st.event_id = event_stats.id AND ct.slug = CAST(:citySlug AS TEXT)
              ) OR is_high_demand = TRUE)
            ORDER BY is_high_demand DESC, popularity_score DESC, id ASC
            LIMIT :limit
            """;
    return jdbc.query(
        sql,
        new MapSqlParameterSource().addValue("citySlug", citySlug).addValue("limit", limit),
        EventSummarySqlSupport::mapRow);
  }

  @Override
  public List<EventSummary> listRecommendedEvents(String citySlug, int limit) {
    String sql =
        EVENT_SUMMARY_FROM_CTE
            + """
            SELECT * FROM event_stats
            WHERE status <> 'CANCELLED'
              AND (CAST(:citySlug AS TEXT) IS NULL OR EXISTS (
                SELECT 1 FROM showtimes st
                JOIN venues vn ON vn.id = st.venue_id
                JOIN cities ct ON ct.id = vn.city_id
                WHERE st.event_id = event_stats.id AND ct.slug = CAST(:citySlug AS TEXT)
              ))
            ORDER BY popularity_score DESC, id ASC
            LIMIT :limit
            """;
    return jdbc.query(
        sql,
        new MapSqlParameterSource().addValue("citySlug", citySlug).addValue("limit", limit),
        EventSummarySqlSupport::mapRow);
  }

  @Override
  public List<EventSummary> listTrendingEvents(int limit) {
    String sql =
        EVENT_SUMMARY_FROM_CTE
            + """
            SELECT * FROM event_stats
            WHERE status IN ('ON_SALE', 'OFF_SALE', 'SOLD_OUT')
            ORDER BY popularity_score DESC, id ASC
            LIMIT :limit
            """;
    return jdbc.query(sql, Map.of("limit", limit), EventSummarySqlSupport::mapRow);
  }

  @Override
  public List<EventSummary> listEventsInWindow(
      String citySlug, Instant from, Instant to, int limit) {
    String sql =
        EVENT_SUMMARY_FROM_CTE
            + """
            SELECT * FROM event_stats
            WHERE EXISTS (
              SELECT 1 FROM showtimes st
              JOIN venues vn ON vn.id = st.venue_id
              JOIN cities ct ON ct.id = vn.city_id
              WHERE st.event_id = event_stats.id
                AND st.start_time >= :fromTime
                AND st.start_time < :toTime
                AND (CAST(:citySlug AS TEXT) IS NULL OR ct.slug = CAST(:citySlug AS TEXT))
            )
            ORDER BY popularity_score DESC, id ASC
            LIMIT :limit
            """;
    return jdbc.query(
        sql,
        new MapSqlParameterSource()
            .addValue("citySlug", citySlug)
            .addValue("fromTime", Timestamp.from(from))
            .addValue("toTime", Timestamp.from(to))
            .addValue("limit", limit),
        EventSummarySqlSupport::mapRow);
  }

  @Override
  public List<EventSummary> listEventsByCategory(
      String citySlug, EventCategory category, int limit) {
    String sql =
        EVENT_SUMMARY_FROM_CTE
            + """
            SELECT * FROM event_stats
            WHERE category = :category
              AND (CAST(:citySlug AS TEXT) IS NULL OR EXISTS (
                SELECT 1 FROM showtimes st
                JOIN venues vn ON vn.id = st.venue_id
                JOIN cities ct ON ct.id = vn.city_id
                WHERE st.event_id = event_stats.id AND ct.slug = CAST(:citySlug AS TEXT)
              ))
            ORDER BY popularity_score DESC, id ASC
            LIMIT :limit
            """;
    return jdbc.query(
        sql,
        new MapSqlParameterSource()
            .addValue("category", category.name())
            .addValue("citySlug", citySlug)
            .addValue("limit", limit),
        EventSummarySqlSupport::mapRow);
  }

  @Override
  public Optional<EventDetail> findEventDetailBySlug(String slug) {
    List<EventDetail> rows =
        jdbc.query(
            """
            SELECT id, title, slug, description, category, genre, language, duration_mins,
                   age_rating, poster_url, banner_url, tags, is_high_demand,
                   ticket_limit_per_order, info, please_note, accessibility_info,
                   on_sale_at, status
            FROM events
            WHERE slug = :slug
            """,
            Map.of("slug", slug),
            (rs, rowNum) -> {
              UUID eventId = UUID.fromString(rs.getString("id"));
              Array tagsArray = rs.getArray("tags");
              List<String> tags =
                  tagsArray == null ? List.of() : Arrays.asList((String[]) tagsArray.getArray());
              Timestamp onSaleTs = rs.getTimestamp("on_sale_at");
              EventCategory category = EventCategory.valueOf(rs.getString("category"));

              List<AttractionSummary> attractions = loadEventAttractions(eventId);
              List<VenueShowtimesGroup> showtimeGroups = loadShowtimesGroupedByVenue(eventId);
              PriceRange priceRange = computePriceRange(showtimeGroups, eventId);
              List<EventSummary> related = loadRelatedEvents(eventId, category);

              return new EventDetail(
                  eventId,
                  rs.getString("title"),
                  rs.getString("slug"),
                  rs.getString("description"),
                  category,
                  rs.getString("genre"),
                  rs.getString("language"),
                  rs.getInt("duration_mins"),
                  rs.getString("age_rating"),
                  rs.getString("poster_url"),
                  rs.getString("banner_url"),
                  tags,
                  rs.getBoolean("is_high_demand"),
                  rs.getInt("ticket_limit_per_order"),
                  rs.getString("info"),
                  rs.getString("please_note"),
                  rs.getString("accessibility_info"),
                  onSaleTs == null ? null : onSaleTs.toInstant(),
                  EventStatus.valueOf(rs.getString("status")),
                  priceRange,
                  attractions,
                  showtimeGroups,
                  related);
            });
    return rows.stream().findFirst();
  }

  private List<AttractionSummary> loadEventAttractions(UUID eventId) {
    return jdbc.query(
        """
        SELECT a.id, a.name, a.slug, a.primary_genre, a.image_url,
               (SELECT COUNT(DISTINCT ea2.event_id) FROM event_attractions ea2 WHERE ea2.attraction_id = a.id) AS event_count
        FROM event_attractions ea
        JOIN attractions a ON a.id = ea.attraction_id
        WHERE ea.event_id = :eventId
        ORDER BY ea.billing_order ASC
        """,
        Map.of("eventId", eventId),
        (rs, rowNum) ->
            new AttractionSummary(
                UUID.fromString(rs.getString("id")),
                rs.getString("name"),
                rs.getString("slug"),
                rs.getString("primary_genre"),
                rs.getString("image_url"),
                rs.getInt("event_count")));
  }

  private List<VenueShowtimesGroup> loadShowtimesGroupedByVenue(UUID eventId) {
    String sql =
        """
        SELECT
          v.id AS venue_id,
          v.name AS venue_name,
          v.slug AS venue_slug,
          c.name AS city_name,
          c.slug AS city_slug,
          v.address,
          v.latitude,
          v.longitude,
          v.timezone,
          v.parking_info,
          v.accessibility_info,
          st.id AS showtime_id,
          st.start_time,
          st.end_time,
          st.status AS showtime_status,
          st.dynamic_pricing_enabled,
          st.ga_available_count,
          COALESCE(seat_stats.avail_reserved, 0) AS avail_reserved,
          COALESCE(seat_stats.total_reserved, 0) AS total_reserved,
          COALESCE(sec_stats.min_price, 99900) AS min_price,
          COALESCE(sec_stats.currency, 'INR') AS currency
        FROM showtimes st
        JOIN venues v ON v.id = st.venue_id
        JOIN cities c ON c.id = v.city_id
        LEFT JOIN LATERAL (
          SELECT
            COUNT(*) FILTER (WHERE ss.status = 'AVAILABLE') AS avail_reserved,
            COUNT(*) AS total_reserved
          FROM show_seats ss
          WHERE ss.showtime_id = st.id
        ) seat_stats ON TRUE
        LEFT JOIN LATERAL (
          SELECT MIN(vs.base_price_minor_units) AS min_price, MIN(vs.currency) AS currency
          FROM venue_sections vs
          WHERE vs.venue_id = v.id
        ) sec_stats ON TRUE
        WHERE st.event_id = :eventId
        ORDER BY v.name ASC, st.start_time ASC
        """;

    Map<UUID, VenueShowtimesGroup> groups = new LinkedHashMap<>();
    jdbc.query(
        sql,
        Map.of("eventId", eventId),
        rs -> {
          UUID venueId = UUID.fromString(rs.getString("venue_id"));
          VenueShowtimesGroup group =
              groups.computeIfAbsent(
                  venueId,
                  id -> {
                    try {
                      return new VenueShowtimesGroup(
                          venueId,
                          rs.getString("venue_name"),
                          rs.getString("venue_slug"),
                          rs.getString("city_name"),
                          rs.getString("city_slug"),
                          rs.getString("address"),
                          rs.getDouble("latitude"),
                          rs.getDouble("longitude"),
                          rs.getString("timezone"),
                          rs.getString("parking_info"),
                          rs.getString("accessibility_info"),
                          new ArrayList<>());
                    } catch (java.sql.SQLException e) {
                      throw new IllegalStateException(e);
                    }
                  });

          int avail = rs.getInt("avail_reserved") + rs.getInt("ga_available_count");
          int total = rs.getInt("total_reserved") + rs.getInt("ga_available_count");
          ShowtimeStatus status = ShowtimeStatus.valueOf(rs.getString("showtime_status"));
          ShowtimeAvailability availability = ShowtimeAvailability.classify(status, avail, total);

          group
              .showtimes()
              .add(
                  new ShowtimeSlot(
                      UUID.fromString(rs.getString("showtime_id")),
                      rs.getTimestamp("start_time").toInstant(),
                      rs.getTimestamp("end_time").toInstant(),
                      status,
                      availability,
                      avail,
                      total,
                      rs.getLong("min_price"),
                      rs.getString("currency"),
                      rs.getBoolean("dynamic_pricing_enabled")));
        });

    return List.copyOf(groups.values());
  }

  private PriceRange computePriceRange(List<VenueShowtimesGroup> groups, UUID eventId) {
    if (groups.isEmpty()) {
      return null;
    }
    List<PriceRange> ranges =
        jdbc.query(
            """
            SELECT MIN(vs.base_price_minor_units) AS min_p, MAX(vs.base_price_minor_units) AS max_p, MIN(vs.currency) AS cur
            FROM showtimes st
            JOIN venue_sections vs ON vs.venue_id = st.venue_id
            WHERE st.event_id = :eventId
            """,
            Map.of("eventId", eventId),
            (rs, rowNum) -> {
              long minP = rs.getLong("min_p");
              if (rs.wasNull()) return null;
              return new PriceRange(minP, rs.getLong("max_p"), rs.getString("cur"));
            });
    return ranges.stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
  }

  private List<EventSummary> loadRelatedEvents(UUID eventId, EventCategory category) {
    String sql =
        EVENT_SUMMARY_FROM_CTE
            + """
            SELECT * FROM event_stats
            WHERE id <> :eventId AND category = :category AND status IN ('ON_SALE', 'OFF_SALE')
            ORDER BY popularity_score DESC, id ASC
            LIMIT 6
            """;
    return jdbc.query(
        sql,
        Map.of("eventId", eventId, "category", category.name()),
        EventSummarySqlSupport::mapRow);
  }

  @Override
  public Optional<AttractionDetail> findAttractionDetailBySlug(String slug) {
    List<AttractionDetail> list =
        jdbc.query(
            """
            SELECT id, name, slug, bio, primary_genre, image_url, banner_url, social_links::text AS social_json
            FROM attractions
            WHERE slug = :slug
            """,
            Map.of("slug", slug),
            (rs, rowNum) -> {
              UUID id = UUID.fromString(rs.getString("id"));
              Map<String, String> social = parseSocialLinks(rs.getString("social_json"));
              List<EventSummary> upcoming = loadAttractionEvents(id);
              return new AttractionDetail(
                  id,
                  rs.getString("name"),
                  rs.getString("slug"),
                  rs.getString("bio"),
                  rs.getString("primary_genre"),
                  rs.getString("image_url"),
                  rs.getString("banner_url"),
                  social,
                  0L,
                  false,
                  upcoming);
            });
    return list.stream().findFirst();
  }

  private List<EventSummary> loadAttractionEvents(UUID attractionId) {
    String sql =
        EVENT_SUMMARY_FROM_CTE
            + """
            SELECT es.* FROM event_stats es
            JOIN event_attractions ea ON ea.event_id = es.id
            WHERE ea.attraction_id = :attractionId
            ORDER BY es.popularity_score DESC, es.id ASC
            LIMIT 12
            """;
    return jdbc.query(sql, Map.of("attractionId", attractionId), EventSummarySqlSupport::mapRow);
  }

  @Override
  public Optional<VenueDetail> findVenueDetailBySlug(String slug) {
    List<VenueDetail> list =
        jdbc.query(
            """
            SELECT v.id, v.name, v.slug, c.name AS city_name, c.slug AS city_slug,
                   v.address, v.latitude, v.longitude, v.timezone, v.parking_info,
                   v.accessibility_info, v.total_capacity
            FROM venues v
            JOIN cities c ON c.id = v.city_id
            WHERE v.slug = :slug
            """,
            Map.of("slug", slug),
            (rs, rowNum) -> {
              UUID id = UUID.fromString(rs.getString("id"));
              List<VenueSectionSummary> sections = loadVenueSections(id);
              List<EventSummary> upcoming = loadVenueEvents(id);
              return new VenueDetail(
                  id,
                  rs.getString("name"),
                  rs.getString("slug"),
                  rs.getString("city_name"),
                  rs.getString("city_slug"),
                  rs.getString("address"),
                  rs.getDouble("latitude"),
                  rs.getDouble("longitude"),
                  rs.getString("timezone"),
                  rs.getString("parking_info"),
                  rs.getString("accessibility_info"),
                  rs.getInt("total_capacity"),
                  0L,
                  false,
                  sections,
                  upcoming);
            });
    return list.stream().findFirst();
  }

  private List<VenueSectionSummary> loadVenueSections(UUID venueId) {
    return jdbc.query(
        """
        SELECT vs.id, vs.name, vs.tier_type, vs.base_price_minor_units, vs.currency,
               vs.color_hex, vs.kind,
               COALESCE(vs.ga_capacity, (SELECT COUNT(*) FROM seats s WHERE s.section_id = vs.id)) AS capacity
        FROM venue_sections vs
        WHERE vs.venue_id = :venueId
        ORDER BY vs.display_order ASC
        """,
        Map.of("venueId", venueId),
        (rs, rowNum) ->
            new VenueSectionSummary(
                UUID.fromString(rs.getString("id")),
                rs.getString("name"),
                rs.getString("tier_type"),
                rs.getLong("base_price_minor_units"),
                rs.getString("currency"),
                rs.getString("color_hex"),
                rs.getString("kind"),
                rs.getInt("capacity")));
  }

  private List<EventSummary> loadVenueEvents(UUID venueId) {
    String sql =
        EVENT_SUMMARY_FROM_CTE
            + """
            SELECT * FROM event_stats
            WHERE EXISTS (
              SELECT 1 FROM showtimes st WHERE st.event_id = event_stats.id AND st.venue_id = :venueId
            )
            ORDER BY popularity_score DESC, id ASC
            LIMIT 12
            """;
    return jdbc.query(sql, Map.of("venueId", venueId), EventSummarySqlSupport::mapRow);
  }

  private Map<String, String> parseSocialLinks(String json) {
    if (json == null || json.isBlank()) {
      return Map.of();
    }
    try {
      return objectMapper.readValue(json, new TypeReference<>() {});
    } catch (Exception ex) {
      return Map.of();
    }
  }
}
