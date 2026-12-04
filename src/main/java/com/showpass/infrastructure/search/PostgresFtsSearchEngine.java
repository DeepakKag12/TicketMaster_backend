package com.showpass.infrastructure.search;

import static com.showpass.infrastructure.persistence.adapter.EventSummarySqlSupport.EVENT_SUMMARY_FROM_CTE;

import com.showpass.domain.model.CatalogModels.AttractionSummary;
import com.showpass.domain.model.CatalogModels.CursorPage;
import com.showpass.domain.model.CatalogModels.CursorPageInfo;
import com.showpass.domain.model.CatalogModels.EventSearchQuery;
import com.showpass.domain.model.CatalogModels.EventSortOrder;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.SearchSuggestions;
import com.showpass.domain.model.CatalogModels.SuggestItem;
import com.showpass.domain.model.CatalogModels.VenueSummary;
import com.showpass.domain.model.FavoriteTargetType;
import com.showpass.domain.port.SearchEngine;
import com.showpass.infrastructure.persistence.adapter.EventSummarySqlSupport;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** PostgreSQL full-text (weighted tsvector) + pg_trgm trigram similarity SearchEngine adapter. */
@Component
public class PostgresFtsSearchEngine implements SearchEngine {

  private final NamedParameterJdbcTemplate jdbc;

  public PostgresFtsSearchEngine(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public SearchSuggestions suggest(String query, String citySlug) {
    String q = query == null ? "" : query.trim();
    if (q.isEmpty()) {
      return new SearchSuggestions("", List.of(), List.of(), List.of());
    }
    String city = (citySlug == null || citySlug.isBlank()) ? null : citySlug.trim().toLowerCase();

    List<SuggestItem> events =
        jdbc.query(
            """
            SELECT e.id, e.title, e.slug, e.genre, e.poster_url,
              (
                COALESCE(ts_rank(e.search_vector, websearch_to_tsquery('english', :q)), 0) * 2.0 +
                GREATEST(word_similarity(:q, e.title), similarity(e.title, :q)) +
                COALESCE((
                  SELECT MAX(similarity(a.name, :q))
                  FROM event_attractions ea
                  JOIN attractions a ON a.id = ea.attraction_id
                  WHERE ea.event_id = e.id
                ), 0)
              ) AS score
            FROM events e
            WHERE (
              e.search_vector @@ websearch_to_tsquery('english', :q)
              OR e.title ILIKE :likeQ
              OR word_similarity(:q, e.title) >= 0.30
              OR EXISTS (
                SELECT 1 FROM event_attractions ea
                JOIN attractions a ON a.id = ea.attraction_id
                WHERE ea.event_id = e.id
                  AND (a.search_vector @@ websearch_to_tsquery('english', :q)
                       OR a.name ILIKE :likeQ
                       OR similarity(a.name, :q) >= 0.25)
              )
            )
            AND (CAST(:city AS TEXT) IS NULL OR EXISTS (
              SELECT 1 FROM showtimes st
              JOIN venues vn ON vn.id = st.venue_id
              JOIN cities ct ON ct.id = vn.city_id
              WHERE st.event_id = e.id AND ct.slug = CAST(:city AS TEXT)
            ))
            ORDER BY score DESC, e.popularity_score DESC
            LIMIT 5
            """,
            new MapSqlParameterSource()
                .addValue("q", q)
                .addValue("likeQ", "%" + q + "%")
                .addValue("city", city),
            (rs, rowNum) ->
                new SuggestItem(
                    UUID.fromString(rs.getString("id")),
                    rs.getString("title"),
                    rs.getString("slug"),
                    FavoriteTargetType.EVENT,
                    rs.getString("genre"),
                    rs.getString("poster_url")));

    List<SuggestItem> attractions =
        jdbc.query(
            """
            SELECT id, name, slug, primary_genre, image_url,
              (COALESCE(ts_rank(search_vector, websearch_to_tsquery('english', :q)), 0) * 2.0 +
               GREATEST(similarity(name, :q), word_similarity(:q, name))) AS score
            FROM attractions
            WHERE search_vector @@ websearch_to_tsquery('english', :q)
               OR name ILIKE :likeQ
               OR similarity(name, :q) >= 0.25
               OR word_similarity(:q, name) >= 0.32
            ORDER BY score DESC, name ASC
            LIMIT 4
            """,
            new MapSqlParameterSource().addValue("q", q).addValue("likeQ", "%" + q + "%"),
            (rs, rowNum) ->
                new SuggestItem(
                    UUID.fromString(rs.getString("id")),
                    rs.getString("name"),
                    rs.getString("slug"),
                    FavoriteTargetType.ATTRACTION,
                    rs.getString("primary_genre"),
                    rs.getString("image_url")));

    List<SuggestItem> venues =
        jdbc.query(
            """
            SELECT v.id, v.name, v.slug, c.name AS city_name,
              (COALESCE(ts_rank(v.search_vector, websearch_to_tsquery('english', :q)), 0) * 2.0 +
               GREATEST(similarity(v.name, :q), word_similarity(:q, v.name))) AS score
            FROM venues v
            JOIN cities c ON c.id = v.city_id
            WHERE (v.search_vector @@ websearch_to_tsquery('english', :q)
               OR v.name ILIKE :likeQ
               OR similarity(v.name, :q) >= 0.25
               OR word_similarity(:q, v.name) >= 0.32)
              AND (CAST(:city AS TEXT) IS NULL OR c.slug = CAST(:city AS TEXT))
            ORDER BY score DESC, v.name ASC
            LIMIT 4
            """,
            new MapSqlParameterSource()
                .addValue("q", q)
                .addValue("likeQ", "%" + q + "%")
                .addValue("city", city),
            (rs, rowNum) ->
                new SuggestItem(
                    UUID.fromString(rs.getString("id")),
                    rs.getString("name"),
                    rs.getString("slug"),
                    FavoriteTargetType.VENUE,
                    rs.getString("city_name"),
                    null));

    return new SearchSuggestions(q, events, attractions, venues);
  }

  @Override
  public CursorPage<EventSummary> searchEvents(EventSearchQuery query) {
    int limit = Math.min(Math.max(query.limit() <= 0 ? 20 : query.limit(), 1), 50);
    int offset = CursorCodec.decodeOffset(query.cursor());

    String q = (query.query() == null || query.query().isBlank()) ? null : query.query().trim();
    String city =
        (query.citySlug() == null || query.citySlug().isBlank())
            ? null
            : query.citySlug().trim().toLowerCase();
    String genre = (query.genre() == null || query.genre().isBlank()) ? null : query.genre().trim();
    String language =
        (query.language() == null || query.language().isBlank()) ? null : query.language().trim();

    String orderClause =
        switch (query.sort() == null ? EventSortOrder.POPULARITY : query.sort()) {
          case DATE -> "next_showtime_start ASC NULLS LAST, popularity_score DESC, id ASC";
          case PRICE_ASC -> "min_price_minor_units ASC NULLS LAST, popularity_score DESC, id ASC";
          case PRICE_DESC -> "min_price_minor_units DESC NULLS LAST, popularity_score DESC, id ASC";
          case POPULARITY ->
              q != null
                  ? "match_rank DESC, popularity_score DESC, id ASC"
                  : "popularity_score DESC, id ASC";
        };

    String sql =
        EVENT_SUMMARY_FROM_CTE
            + """
            , ranked_events AS (
              SELECT
                es.*,
                CASE
                  WHEN CAST(:q AS TEXT) IS NULL THEN 0.0
                  ELSE (
                    COALESCE(ts_rank(ev.search_vector, websearch_to_tsquery('english', CAST(:q AS TEXT))), 0.0) * 2.0 +
                    GREATEST(word_similarity(CAST(:q AS TEXT), es.title), similarity(es.title, CAST(:q AS TEXT))) +
                    COALESCE((
                      SELECT MAX(similarity(a.name, CAST(:q AS TEXT)))
                      FROM event_attractions ea
                      JOIN attractions a ON a.id = ea.attraction_id
                      WHERE ea.event_id = es.id
                    ), 0.0)
                  )
                END AS match_rank
              FROM event_stats es
              JOIN events ev ON ev.id = es.id
              WHERE (CAST(:category AS TEXT) IS NULL OR es.category = CAST(:category AS TEXT))
                AND (CAST(:genre AS TEXT) IS NULL OR LOWER(es.genre) = LOWER(CAST(:genre AS TEXT)))
                AND (CAST(:language AS TEXT) IS NULL OR LOWER(es.language) = LOWER(CAST(:language AS TEXT)))
                AND (CAST(:minPrice AS BIGINT) IS NULL OR COALESCE(es.min_price_minor_units, 0) >= CAST(:minPrice AS BIGINT))
                AND (CAST(:maxPrice AS BIGINT) IS NULL OR COALESCE(es.min_price_minor_units, 0) <= CAST(:maxPrice AS BIGINT))
                AND (CAST(:city AS TEXT) IS NULL OR EXISTS (
                  SELECT 1 FROM showtimes st
                  JOIN venues vn ON vn.id = st.venue_id
                  JOIN cities ct ON ct.id = vn.city_id
                  WHERE st.event_id = es.id AND ct.slug = CAST(:city AS TEXT)
                ))
                AND ((CAST(:dateFrom AS TIMESTAMPTZ) IS NULL AND CAST(:dateTo AS TIMESTAMPTZ) IS NULL) OR EXISTS (
                  SELECT 1 FROM showtimes st
                  WHERE st.event_id = es.id
                    AND (CAST(:dateFrom AS TIMESTAMPTZ) IS NULL OR st.start_time >= CAST(:dateFrom AS TIMESTAMPTZ))
                    AND (CAST(:dateTo AS TIMESTAMPTZ) IS NULL OR st.start_time <= CAST(:dateTo AS TIMESTAMPTZ))
                ))
                AND (CAST(:q AS TEXT) IS NULL OR (
                  ev.search_vector @@ websearch_to_tsquery('english', CAST(:q AS TEXT))
                  OR es.title ILIKE CAST(:likeQ AS TEXT)
                  OR word_similarity(CAST(:q AS TEXT), es.title) >= 0.30
                  OR EXISTS (
                    SELECT 1 FROM event_attractions ea
                    JOIN attractions a ON a.id = ea.attraction_id
                    WHERE ea.event_id = es.id
                      AND (a.search_vector @@ websearch_to_tsquery('english', CAST(:q AS TEXT))
                           OR a.name ILIKE CAST(:likeQ AS TEXT)
                           OR similarity(a.name, CAST(:q AS TEXT)) >= 0.25)
                  )
                ))
            )
            SELECT * FROM ranked_events
            ORDER BY\s"""
            + orderClause
            + " LIMIT :fetchLimit OFFSET :offset";

    MapSqlParameterSource params =
        new MapSqlParameterSource()
            .addValue("q", q)
            .addValue("likeQ", q == null ? null : "%" + q + "%")
            .addValue("category", query.category() == null ? null : query.category().name())
            .addValue("genre", genre)
            .addValue("language", language)
            .addValue("city", city)
            .addValue("minPrice", query.minPriceMinor())
            .addValue("maxPrice", query.maxPriceMinor())
            .addValue(
                "dateFrom", query.dateFrom() == null ? null : Timestamp.from(query.dateFrom()))
            .addValue("dateTo", query.dateTo() == null ? null : Timestamp.from(query.dateTo()))
            .addValue("fetchLimit", limit + 1)
            .addValue("offset", offset);

    List<EventSummary> fetched = jdbc.query(sql, params, EventSummarySqlSupport::mapRow);
    boolean hasMore = fetched.size() > limit;
    List<EventSummary> items = hasMore ? fetched.subList(0, limit) : fetched;
    String nextCursor = hasMore ? CursorCodec.encodeOffset(offset + limit) : null;
    return new CursorPage<>(items, new CursorPageInfo(nextCursor, hasMore, limit));
  }

  @Override
  public CursorPage<AttractionSummary> searchAttractions(String query, String cursor, int limit) {
    int safeLimit = Math.min(Math.max(limit <= 0 ? 20 : limit, 1), 50);
    int offset = CursorCodec.decodeOffset(cursor);
    String q = (query == null || query.isBlank()) ? null : query.trim();

    List<AttractionSummary> fetched =
        jdbc.query(
            """
            SELECT a.id, a.name, a.slug, a.primary_genre, a.image_url,
              (SELECT COUNT(DISTINCT ea.event_id) FROM event_attractions ea WHERE ea.attraction_id = a.id) AS upcoming_count
            FROM attractions a
            WHERE CAST(:q AS TEXT) IS NULL
               OR a.search_vector @@ websearch_to_tsquery('english', CAST(:q AS TEXT))
               OR a.name ILIKE CAST(:likeQ AS TEXT)
               OR similarity(a.name, CAST(:q AS TEXT)) >= 0.25
               OR word_similarity(CAST(:q AS TEXT), a.name) >= 0.32
            ORDER BY
              CASE WHEN CAST(:q AS TEXT) IS NULL THEN 0.0
                   ELSE (COALESCE(ts_rank(a.search_vector, websearch_to_tsquery('english', CAST(:q AS TEXT))), 0.0) * 2.0 +
                         GREATEST(similarity(a.name, CAST(:q AS TEXT)), word_similarity(CAST(:q AS TEXT), a.name)))
              END DESC,
              a.name ASC
            LIMIT :fetchLimit OFFSET :offset
            """,
            new MapSqlParameterSource()
                .addValue("q", q)
                .addValue("likeQ", q == null ? null : "%" + q + "%")
                .addValue("fetchLimit", safeLimit + 1)
                .addValue("offset", offset),
            (rs, rowNum) ->
                new AttractionSummary(
                    UUID.fromString(rs.getString("id")),
                    rs.getString("name"),
                    rs.getString("slug"),
                    rs.getString("primary_genre"),
                    rs.getString("image_url"),
                    rs.getInt("upcoming_count")));

    boolean hasMore = fetched.size() > safeLimit;
    List<AttractionSummary> items = hasMore ? fetched.subList(0, safeLimit) : fetched;
    String nextCursor = hasMore ? CursorCodec.encodeOffset(offset + safeLimit) : null;
    return new CursorPage<>(items, new CursorPageInfo(nextCursor, hasMore, safeLimit));
  }

  @Override
  public CursorPage<VenueSummary> searchVenues(
      String query, String citySlug, String cursor, int limit) {
    int safeLimit = Math.min(Math.max(limit <= 0 ? 20 : limit, 1), 50);
    int offset = CursorCodec.decodeOffset(cursor);
    String q = (query == null || query.isBlank()) ? null : query.trim();
    String city = (citySlug == null || citySlug.isBlank()) ? null : citySlug.trim().toLowerCase();

    List<VenueSummary> fetched =
        jdbc.query(
            """
            SELECT v.id, v.name, v.slug, c.name AS city_name, c.slug AS city_slug, v.address, v.total_capacity
            FROM venues v
            JOIN cities c ON c.id = v.city_id
            WHERE (CAST(:city AS TEXT) IS NULL OR c.slug = CAST(:city AS TEXT))
              AND (CAST(:q AS TEXT) IS NULL
                   OR v.search_vector @@ websearch_to_tsquery('english', CAST(:q AS TEXT))
                   OR v.name ILIKE CAST(:likeQ AS TEXT)
                   OR similarity(v.name, CAST(:q AS TEXT)) >= 0.25
                   OR word_similarity(CAST(:q AS TEXT), v.name) >= 0.32)
            ORDER BY
              CASE WHEN CAST(:q AS TEXT) IS NULL THEN 0.0
                   ELSE (COALESCE(ts_rank(v.search_vector, websearch_to_tsquery('english', CAST(:q AS TEXT))), 0.0) * 2.0 +
                         GREATEST(similarity(v.name, CAST(:q AS TEXT)), word_similarity(CAST(:q AS TEXT), v.name)))
              END DESC,
              v.name ASC
            LIMIT :fetchLimit OFFSET :offset
            """,
            new MapSqlParameterSource()
                .addValue("q", q)
                .addValue("likeQ", q == null ? null : "%" + q + "%")
                .addValue("city", city)
                .addValue("fetchLimit", safeLimit + 1)
                .addValue("offset", offset),
            (rs, rowNum) ->
                new VenueSummary(
                    UUID.fromString(rs.getString("id")),
                    rs.getString("name"),
                    rs.getString("slug"),
                    rs.getString("city_name"),
                    rs.getString("city_slug"),
                    rs.getString("address"),
                    rs.getInt("total_capacity")));

    boolean hasMore = fetched.size() > safeLimit;
    List<VenueSummary> items = hasMore ? fetched.subList(0, safeLimit) : fetched;
    String nextCursor = hasMore ? CursorCodec.encodeOffset(offset + safeLimit) : null;
    return new CursorPage<>(items, new CursorPageInfo(nextCursor, hasMore, safeLimit));
  }
}
