package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.SeatTakenException;
import com.showpass.domain.model.EventStatus;
import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.ReservedSeatCandidate;
import com.showpass.domain.model.SeatHoldModels.ShowtimeSalePolicy;
import com.showpass.domain.model.SeatHoldModels.SuggestedAlternative;
import com.showpass.domain.model.SeatType;
import com.showpass.domain.model.ShowtimeStatus;
import com.showpass.domain.port.SeatInventory;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Authoritative PostgreSQL seat & GA inventory adapter enforcing concurrency safety. */
@Repository
public class PostgresSeatInventoryAdapter implements SeatInventory {

  private final NamedParameterJdbcTemplate jdbc;

  public PostgresSeatInventoryAdapter(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<ShowtimeSalePolicy> findShowtimePolicy(UUID showtimeId) {
    List<ShowtimeSalePolicy> rows =
        jdbc.query(
            """
            SELECT st.id AS showtime_id,
                   e.id AS event_id,
                   st.status AS showtime_status,
                   e.status AS event_status,
                   e.ticket_limit_per_order,
                   e.is_high_demand
            FROM showtimes st
            JOIN events e ON e.id = st.event_id
            WHERE st.id = :showtimeId
            """,
            Map.of("showtimeId", showtimeId),
            (rs, rowNum) ->
                new ShowtimeSalePolicy(
                    rs.getObject("showtime_id", UUID.class),
                    rs.getObject("event_id", UUID.class),
                    ShowtimeStatus.valueOf(rs.getString("showtime_status")),
                    EventStatus.valueOf(rs.getString("event_status")),
                    rs.getInt("ticket_limit_per_order"),
                    "INR",
                    rs.getBoolean("is_high_demand")));
    return rows.stream().findFirst();
  }

  @Override
  public ShowtimeCapacitySummary findShowtimeCapacity(UUID showtimeId) {
    return jdbc.queryForObject(
        """
        SELECT
            (SELECT COUNT(*) FROM show_seats WHERE showtime_id = :showtimeId)
            + COALESCE((SELECT SUM(capacity) FROM showtime_ga_inventory WHERE showtime_id = :showtimeId), 0) AS total_cap,
            (SELECT COUNT(*) FROM show_seats WHERE showtime_id = :showtimeId AND status = 'AVAILABLE')
            + COALESCE((SELECT SUM(GREATEST(capacity - sold_or_held, 0)) FROM showtime_ga_inventory WHERE showtime_id = :showtimeId), 0) AS remaining_cap
        """,
        Map.of("showtimeId", showtimeId),
        (rs, rowNum) ->
            new ShowtimeCapacitySummary(rs.getInt("total_cap"), rs.getInt("remaining_cap")));
  }

  @Override
  public List<HeldItemView> lockManualSeats(
      UUID showtimeId, List<UUID> seatIds, UUID userId, Instant now, Instant lockedUntil) {
    if (seatIds == null || seatIds.isEmpty()) {
      return List.of();
    }
    var params =
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("seatIds", seatIds)
            .addValue("userId", userId)
            .addValue("now", Timestamp.from(now))
            .addValue("lockedUntil", Timestamp.from(lockedUntil));

    return jdbc.query(
        """
        UPDATE show_seats ss
        SET status = 'LOCKED',
            locked_by_user_id = :userId,
            locked_until = :lockedUntil,
            version = ss.version + 1
        FROM seats s
        JOIN venue_sections vs ON vs.id = s.section_id
        WHERE ss.seat_id = s.id
          AND ss.showtime_id = :showtimeId
          AND ss.seat_id IN (:seatIds)
          AND (ss.status = 'AVAILABLE' OR (ss.status = 'LOCKED' AND ss.locked_until < :now))
        RETURNING ss.id AS show_seat_id,
                  s.id AS seat_id,
                  s.section_id,
                  vs.name AS section_name,
                  s.row_label,
                  s.seat_number,
                  ss.current_price_minor_units,
                  ss.currency
        """,
        params,
        (rs, rowNum) ->
            new HeldItemView(
                rs.getObject("show_seat_id", UUID.class),
                rs.getObject("seat_id", UUID.class),
                rs.getObject("section_id", UUID.class),
                rs.getString("section_name"),
                rs.getString("row_label"),
                rs.getString("seat_number"),
                1,
                rs.getLong("current_price_minor_units"),
                rs.getString("currency")));
  }

  @Override
  public List<UUID> findUnavailableSeatIds(
      UUID showtimeId, List<UUID> requestedSeatIds, Instant now) {
    if (requestedSeatIds == null || requestedSeatIds.isEmpty()) {
      return List.of();
    }
    var params =
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("seatIds", requestedSeatIds)
            .addValue("now", Timestamp.from(now));

    return jdbc.query(
        """
        SELECT seat_id
        FROM show_seats
        WHERE showtime_id = :showtimeId
          AND seat_id IN (:seatIds)
          AND NOT (status = 'AVAILABLE' OR (status = 'LOCKED' AND locked_until < :now))
        """,
        params,
        (rs, rowNum) -> rs.getObject("seat_id", UUID.class));
  }

  @Override
  public List<SuggestedAlternative> findSuggestedAlternatives(
      UUID showtimeId, List<UUID> excludeSeatIds, int limit, Instant now) {
    var params =
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("now", Timestamp.from(now))
            .addValue("limit", Math.max(1, limit));

    String excludeClause = "";
    if (excludeSeatIds != null && !excludeSeatIds.isEmpty()) {
      excludeClause = "AND s.id NOT IN (:excludeIds)";
      params.addValue("excludeIds", excludeSeatIds);
    }

    String sql =
        """
        SELECT s.id AS seat_id,
               s.section_id,
               vs.name AS section_name,
               s.row_label,
               s.seat_number,
               ss.current_price_minor_units
        FROM show_seats ss
        JOIN seats s ON s.id = ss.seat_id
        JOIN venue_sections vs ON vs.id = s.section_id
        WHERE ss.showtime_id = :showtimeId
          AND (ss.status = 'AVAILABLE' OR (ss.status = 'LOCKED' AND ss.locked_until < :now))
          %s
        ORDER BY vs.display_order ASC, s.grid_y ASC, s.grid_x ASC
        LIMIT :limit
        """
            .formatted(excludeClause);

    return jdbc.query(
        sql,
        params,
        (rs, rowNum) ->
            new SuggestedAlternative(
                rs.getObject("seat_id", UUID.class),
                rs.getObject("section_id", UUID.class),
                rs.getString("section_name"),
                rs.getString("row_label"),
                rs.getString("seat_number"),
                rs.getLong("current_price_minor_units")));
  }

  @Override
  public List<ReservedSeatCandidate> lockBestAvailableCandidates(
      UUID showtimeId, String tierType, boolean accessibleOnly, Instant now) {
    var params =
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("now", Timestamp.from(now));

    StringBuilder extra = new StringBuilder();
    if (tierType != null && !tierType.isBlank()) {
      extra.append(" AND UPPER(vs.tier_type) = UPPER(:tierType) ");
      params.addValue("tierType", tierType.trim());
    }
    if (accessibleOnly) {
      extra.append(" AND s.seat_type = 'WHEELCHAIR' ");
    }

    String sql =
        """
        SELECT ss.id AS show_seat_id,
               s.id AS seat_id,
               s.section_id,
               vs.name AS section_name,
               vs.tier_type,
               vs.display_order AS tier_display_order,
               s.row_label,
               s.seat_number,
               s.seat_type,
               s.grid_x,
               s.grid_y,
               ss.current_price_minor_units,
               ss.currency
        FROM show_seats ss
        JOIN seats s ON s.id = ss.seat_id
        JOIN venue_sections vs ON vs.id = s.section_id
        WHERE ss.showtime_id = :showtimeId
          AND (ss.status = 'AVAILABLE' OR (ss.status = 'LOCKED' AND ss.locked_until < :now))
          %s
        ORDER BY vs.display_order ASC, s.grid_y ASC, s.grid_x ASC
        FOR UPDATE OF ss SKIP LOCKED
        """
            .formatted(extra.toString());

    return jdbc.query(
        sql,
        params,
        (rs, rowNum) ->
            new ReservedSeatCandidate(
                rs.getObject("show_seat_id", UUID.class),
                rs.getObject("seat_id", UUID.class),
                rs.getObject("section_id", UUID.class),
                rs.getString("section_name"),
                rs.getString("tier_type"),
                rs.getInt("tier_display_order"),
                rs.getString("row_label"),
                rs.getString("seat_number"),
                SeatType.valueOf(rs.getString("seat_type")),
                rs.getInt("grid_x"),
                rs.getInt("grid_y"),
                rs.getLong("current_price_minor_units"),
                rs.getString("currency")));
  }

  @Override
  public void assignLockedSeats(
      UUID showtimeId, List<UUID> seatIds, UUID userId, Instant lockedUntil) {
    if (seatIds == null || seatIds.isEmpty()) {
      return;
    }
    jdbc.update(
        """
        UPDATE show_seats
        SET status = 'LOCKED',
            locked_by_user_id = :userId,
            locked_until = :lockedUntil,
            version = version + 1
        WHERE showtime_id = :showtimeId
          AND seat_id IN (:seatIds)
        """,
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("seatIds", seatIds)
            .addValue("userId", userId)
            .addValue("lockedUntil", Timestamp.from(lockedUntil)));
  }

  @Override
  public GaReservationResult reserveGeneralAdmission(
      UUID showtimeId, UUID sectionId, int quantity) {
    var params =
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("sectionId", sectionId)
            .addValue("qty", quantity);

    List<GaReservationResult> rows =
        jdbc.query(
            """
            UPDATE showtime_ga_inventory ga
            SET sold_or_held = ga.sold_or_held + :qty,
                version = ga.version + 1
            FROM venue_sections vs
            WHERE ga.section_id = vs.id
              AND ga.showtime_id = :showtimeId
              AND ga.section_id = :sectionId
              AND ga.sold_or_held + :qty <= ga.capacity
            RETURNING vs.name AS section_name,
                      vs.base_price_minor_units,
                      vs.currency,
                      (ga.capacity - ga.sold_or_held) AS remaining_after
            """,
            params,
            (rs, rowNum) -> {
              HeldItemView item =
                  new HeldItemView(
                      null,
                      null,
                      sectionId,
                      rs.getString("section_name"),
                      null,
                      null,
                      quantity,
                      rs.getLong("base_price_minor_units"),
                      rs.getString("currency"));
              return new GaReservationResult(item, rs.getInt("remaining_after"));
            });

    if (rows.isEmpty()) {
      Integer exists =
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM showtime_ga_inventory WHERE showtime_id = :showtimeId AND section_id = :sectionId",
              params,
              Integer.class);
      if (exists == null || exists == 0) {
        throw new DomainException(
            ErrorCode.RESOURCE_NOT_FOUND, "General admission section not found for showtime.");
      }
      throw new SeatTakenException(
          ErrorCode.GA_SOLD_OUT,
          "Not enough General Admission tickets remaining in this zone.",
          List.of(),
          List.of());
    }

    return rows.get(0);
  }

  @Override
  public List<ReleasedSeatRef> releaseReservedSeats(
      UUID showtimeId, List<UUID> showSeatIds, UUID userId) {
    if (showSeatIds == null || showSeatIds.isEmpty()) {
      return List.of();
    }
    return jdbc.query(
        """
        UPDATE show_seats ss
        SET status = 'AVAILABLE',
            locked_by_user_id = NULL,
            locked_until = NULL,
            version = ss.version + 1
        FROM seats s
        WHERE ss.seat_id = s.id
          AND ss.showtime_id = :showtimeId
          AND ss.id IN (:showSeatIds)
          AND ss.status = 'LOCKED'
          AND ss.locked_by_user_id = :userId
        RETURNING ss.id AS show_seat_id, ss.seat_id, s.section_id
        """,
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("showSeatIds", showSeatIds)
            .addValue("userId", userId),
        (rs, rowNum) ->
            new ReleasedSeatRef(
                rs.getObject("show_seat_id", UUID.class),
                rs.getObject("seat_id", UUID.class),
                rs.getObject("section_id", UUID.class)));
  }

  @Override
  public int releaseGeneralAdmission(UUID showtimeId, UUID sectionId, int quantity) {
    List<Integer> rows =
        jdbc.query(
            """
            UPDATE showtime_ga_inventory
            SET sold_or_held = GREATEST(0, sold_or_held - :qty),
                version = version + 1
            WHERE showtime_id = :showtimeId
              AND section_id = :sectionId
            RETURNING (capacity - sold_or_held) AS remaining_after
            """,
            Map.of("showtimeId", showtimeId, "sectionId", sectionId, "qty", quantity),
            (rs, rowNum) -> rs.getInt("remaining_after"));
    return rows.isEmpty() ? 0 : Math.max(0, rows.get(0));
  }

  @Override
  public long incrementAvailabilityVersion(UUID showtimeId) {
    Long v =
        jdbc.queryForObject(
            """
            UPDATE showtimes
            SET availability_version = availability_version + 1
            WHERE id = :showtimeId
            RETURNING availability_version
            """,
            Map.of("showtimeId", showtimeId),
            Long.class);
    return v == null ? 1L : v;
  }

  @Override
  public int countUserTicketsForEvent(UUID userId, UUID eventId, Instant now) {
    Integer totalCount =
        jdbc.queryForObject(
            """
            SELECT (
                SELECT COALESCE(SUM(hi.quantity), 0)
                FROM hold_items hi
                JOIN seat_holds sh ON sh.id = hi.hold_id
                JOIN showtimes st ON st.id = sh.showtime_id
                WHERE sh.user_id = :userId
                  AND st.event_id = :eventId
                  AND sh.status = 'ACTIVE'
                  AND sh.expires_at > :now
            ) + (
                SELECT COALESCE(SUM(t.quantity), 0)
                FROM tickets t
                JOIN showtimes st ON st.id = t.showtime_id
                WHERE t.owner_user_id = :userId
                  AND st.event_id = :eventId
                  AND t.status IN ('ACTIVE', 'USED', 'TRANSFER_PENDING', 'RESALE_LISTED')
            ) AS total_tickets
            """,
            Map.of("userId", userId, "eventId", eventId, "now", Timestamp.from(now)),
            Integer.class);
    return totalCount == null ? 0 : totalCount;
  }

  @Override
  public void markSeatsBooked(UUID showtimeId, List<UUID> showSeatIds) {
    if (showSeatIds == null || showSeatIds.isEmpty()) {
      return;
    }
    jdbc.update(
        """
        UPDATE show_seats
        SET status = 'BOOKED',
            locked_by_user_id = NULL,
            locked_until = NULL,
            version = version + 1
        WHERE showtime_id = :showtimeId
          AND id IN (:showSeatIds)
        """,
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("showSeatIds", showSeatIds));
  }

  @Override
  public void releaseBookedSeats(UUID showtimeId, List<UUID> showSeatIds) {
    if (showSeatIds == null || showSeatIds.isEmpty()) {
      return;
    }
    jdbc.update(
        """
        UPDATE show_seats
        SET status = 'AVAILABLE',
            locked_by_user_id = NULL,
            locked_until = NULL,
            version = version + 1
        WHERE showtime_id = :showtimeId
          AND id IN (:showSeatIds)
        """,
        new MapSqlParameterSource()
            .addValue("showtimeId", showtimeId)
            .addValue("showSeatIds", showSeatIds));
  }

  @Override
  public void updateEventAndShowtimesStatus(
      UUID eventId, String eventStatus, String showtimeStatus) {
    jdbc.update(
        "UPDATE events SET status = :eventStatus, updated_at = NOW() WHERE id = :eventId",
        Map.of("eventId", eventId, "eventStatus", eventStatus));
    jdbc.update(
        "UPDATE showtimes SET status = :showtimeStatus WHERE event_id = :eventId",
        Map.of("eventId", eventId, "showtimeStatus", showtimeStatus));
  }
}
