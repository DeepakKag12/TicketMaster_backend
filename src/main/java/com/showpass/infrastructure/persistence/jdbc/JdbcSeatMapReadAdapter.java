package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.model.CatalogModels.ShowtimeSlot;
import com.showpass.domain.model.SeatHoldModels.AvailabilityGa;
import com.showpass.domain.model.SeatHoldModels.AvailabilitySeatStatus;
import com.showpass.domain.model.SeatHoldModels.AvailabilitySnapshot;
import com.showpass.domain.model.SeatHoldModels.HoldView;
import com.showpass.domain.model.SeatHoldModels.SeatMapItem;
import com.showpass.domain.model.SeatHoldModels.SeatMapSection;
import com.showpass.domain.model.SeatHoldModels.SeatMapShowtimeSummary;
import com.showpass.domain.model.SeatHoldModels.SeatMapView;
import com.showpass.domain.model.SeatHoldModels.SeatStatusView;
import com.showpass.domain.model.SeatType;
import com.showpass.domain.model.SectionKind;
import com.showpass.domain.model.ShowtimeAvailability;
import com.showpass.domain.model.ShowtimeStatus;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.SeatHoldStore;
import com.showpass.domain.port.SeatMapReadPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC read adapter querying showtime seat maps, GA inventory, and availability snapshots. */
@Repository
public class JdbcSeatMapReadAdapter implements SeatMapReadPort {

  private final NamedParameterJdbcTemplate jdbc;
  private final SeatHoldStore seatHoldStore;
  private final Clock clock;

  public JdbcSeatMapReadAdapter(
      NamedParameterJdbcTemplate jdbc, SeatHoldStore seatHoldStore, Clock clock) {
    this.jdbc = jdbc;
    this.seatHoldStore = seatHoldStore;
    this.clock = clock;
  }

  @Override
  public Optional<SeatMapView> findSeatMap(
      UUID showtimeId, UUID currentUserId, int maxSeatsPerOrder) {
    var headerOpt = fetchShowtimeHeader(showtimeId);
    if (headerOpt.isEmpty()) {
      return Optional.empty();
    }
    ShowtimeHeader header = headerOpt.get();
    Instant now = clock.now();

    List<ShowtimeSlot> siblingShowtimes = fetchSiblingShowtimes(header.eventId(), header.venueId());
    List<SeatMapItem> seats = fetchSeats(showtimeId, currentUserId, now);

    Map<UUID, Integer> availableBySection = new HashMap<>();
    for (SeatMapItem item : seats) {
      if (item.status() == SeatStatusView.AVAILABLE) {
        availableBySection.merge(item.sectionId(), 1, Integer::sum);
      }
    }

    List<SeatMapSection> sections = fetchSections(showtimeId, header.venueId(), availableBySection);

    HoldView activeHold = null;
    if (currentUserId != null) {
      activeHold =
          seatHoldStore
              .findActiveByUserAndShowtime(currentUserId, showtimeId, now)
              .map(
                  h -> {
                    long subtotal =
                        h.items().stream()
                            .mapToLong(i -> i.unitPriceMinorUnits() * i.quantity())
                            .sum();
                    String currency =
                        h.items().isEmpty() ? header.currency() : h.items().get(0).currency();
                    return new HoldView(
                        h.holdToken(),
                        h.showtimeId(),
                        h.eventId(),
                        h.status(),
                        h.expiresAt(),
                        Math.max(0L, h.expiresAt().getEpochSecond() - now.getEpochSecond()),
                        h.splitWarning(),
                        subtotal,
                        currency,
                        null,
                        h.items());
                  })
              .orElse(null);
    }

    SeatMapShowtimeSummary summary =
        new SeatMapShowtimeSummary(
            header.showtimeId(),
            header.eventId(),
            header.eventTitle(),
            header.eventSlug(),
            header.eventCategory(),
            header.venueName(),
            header.cityName(),
            header.timezone(),
            header.startTime(),
            header.endTime(),
            header.status(),
            header.ticketLimitPerOrder(),
            maxSeatsPerOrder,
            header.highDemand(),
            siblingShowtimes);

    return Optional.of(
        new SeatMapView(summary, header.availabilityVersion(), activeHold, sections, seats));
  }

  @Override
  public Optional<AvailabilitySnapshot> findAvailabilitySnapshot(
      UUID showtimeId, UUID currentUserId) {
    List<Long> versions =
        jdbc.query(
            "SELECT availability_version FROM showtimes WHERE id = :id",
            Map.of("id", showtimeId),
            (rs, rowNum) -> rs.getLong("availability_version"));
    if (versions.isEmpty()) {
      return Optional.empty();
    }
    Instant now = clock.now();
    List<AvailabilitySeatStatus> seats =
        jdbc.query(
            """
            SELECT id, seat_id, status, locked_by_user_id, locked_until
            FROM show_seats
            WHERE showtime_id = :showtimeId
            ORDER BY id
            """,
            Map.of("showtimeId", showtimeId),
            (rs, rowNum) -> {
              SeatStatusView status =
                  resolveSeatStatus(
                      rs.getString("status"),
                      rs.getObject("locked_by_user_id", UUID.class),
                      rs.getTimestamp("locked_until"),
                      currentUserId,
                      now);
              return new AvailabilitySeatStatus(
                  rs.getObject("id", UUID.class), rs.getObject("seat_id", UUID.class), status);
            });

    List<AvailabilityGa> gaSections =
        jdbc.query(
            """
            SELECT section_id, (capacity - sold_or_held) AS remaining
            FROM showtime_ga_inventory
            WHERE showtime_id = :showtimeId
            """,
            Map.of("showtimeId", showtimeId),
            (rs, rowNum) ->
                new AvailabilityGa(
                    rs.getObject("section_id", UUID.class), Math.max(0, rs.getInt("remaining"))));

    return Optional.of(new AvailabilitySnapshot(showtimeId, versions.get(0), seats, gaSections));
  }

  private record ShowtimeHeader(
      UUID showtimeId,
      UUID eventId,
      UUID venueId,
      String eventTitle,
      String eventSlug,
      String eventCategory,
      String venueName,
      String cityName,
      String timezone,
      Instant startTime,
      Instant endTime,
      String status,
      int ticketLimitPerOrder,
      long availabilityVersion,
      boolean highDemand,
      String currency) {}

  private Optional<ShowtimeHeader> fetchShowtimeHeader(UUID showtimeId) {
    List<ShowtimeHeader> rows =
        jdbc.query(
            """
            SELECT st.id AS showtime_id,
                   e.id AS event_id,
                   v.id AS venue_id,
                   e.title AS event_title,
                   e.slug AS event_slug,
                   e.category AS event_category,
                   v.name AS venue_name,
                   c.name AS city_name,
                   v.timezone,
                   st.start_time,
                   st.end_time,
                   st.status,
                   e.ticket_limit_per_order,
                   st.availability_version,
                   e.is_high_demand
            FROM showtimes st
            JOIN events e ON e.id = st.event_id
            JOIN venues v ON v.id = st.venue_id
            JOIN cities c ON c.id = v.city_id
            WHERE st.id = :showtimeId
            """,
            Map.of("showtimeId", showtimeId),
            (rs, rowNum) ->
                new ShowtimeHeader(
                    rs.getObject("showtime_id", UUID.class),
                    rs.getObject("event_id", UUID.class),
                    rs.getObject("venue_id", UUID.class),
                    rs.getString("event_title"),
                    rs.getString("event_slug"),
                    rs.getString("event_category"),
                    rs.getString("venue_name"),
                    rs.getString("city_name"),
                    rs.getString("timezone"),
                    rs.getTimestamp("start_time").toInstant(),
                    rs.getTimestamp("end_time").toInstant(),
                    rs.getString("status"),
                    rs.getInt("ticket_limit_per_order"),
                    rs.getLong("availability_version"),
                    rs.getBoolean("is_high_demand"),
                    "INR"));
    return rows.stream().findFirst();
  }

  private List<ShowtimeSlot> fetchSiblingShowtimes(UUID eventId, UUID venueId) {
    return jdbc.query(
        """
        SELECT st.id,
               st.start_time,
               st.end_time,
               st.status,
               st.dynamic_pricing_enabled,
               st.ga_available_count,
               COALESCE(seat_stats.total_seats, 0) AS total_seats,
               COALESCE(seat_stats.avail_seats, 0) AS avail_seats,
               COALESCE(seat_stats.min_price, sec_stats.min_price, 0) AS min_price
        FROM showtimes st
        LEFT JOIN LATERAL (
            SELECT COUNT(*) AS total_seats,
                   COUNT(*) FILTER (WHERE status = 'AVAILABLE' OR (status = 'LOCKED' AND locked_until < NOW())) AS avail_seats,
                   MIN(current_price_minor_units) AS min_price
            FROM show_seats ss
            WHERE ss.showtime_id = st.id
        ) seat_stats ON TRUE
        LEFT JOIN LATERAL (
            SELECT MIN(base_price_minor_units) AS min_price
            FROM venue_sections vs
            WHERE vs.venue_id = st.venue_id
        ) sec_stats ON TRUE
        WHERE st.event_id = :eventId AND st.venue_id = :venueId
        ORDER BY st.start_time ASC
        """,
        new MapSqlParameterSource().addValue("eventId", eventId).addValue("venueId", venueId),
        (rs, rowNum) -> {
          ShowtimeStatus status = ShowtimeStatus.valueOf(rs.getString("status"));
          int total = rs.getInt("total_seats") + rs.getInt("ga_available_count");
          int avail = rs.getInt("avail_seats") + rs.getInt("ga_available_count");
          ShowtimeAvailability availability;
          if (status == ShowtimeStatus.SOLD_OUT || avail <= 0) {
            availability = ShowtimeAvailability.SOLD_OUT;
          } else if (total > 0 && ((double) avail / total) <= 0.30) {
            availability = ShowtimeAvailability.FILLING_FAST;
          } else {
            availability = ShowtimeAvailability.AVAILABLE;
          }
          return new ShowtimeSlot(
              rs.getObject("id", UUID.class),
              rs.getTimestamp("start_time").toInstant(),
              rs.getTimestamp("end_time").toInstant(),
              status,
              availability,
              avail,
              total,
              rs.getLong("min_price"),
              "INR",
              rs.getBoolean("dynamic_pricing_enabled"));
        });
  }

  private List<SeatMapSection> fetchSections(
      UUID showtimeId, UUID venueId, Map<UUID, Integer> availableBySection) {
    return jdbc.query(
        """
        SELECT vs.id,
               vs.name,
               vs.tier_type,
               vs.kind,
               vs.base_price_minor_units,
               vs.currency,
               vs.color_hex,
               vs.display_order,
               vs.ga_capacity,
               ga.sold_or_held
        FROM venue_sections vs
        LEFT JOIN showtime_ga_inventory ga
               ON ga.section_id = vs.id AND ga.showtime_id = :showtimeId
        WHERE vs.venue_id = :venueId
        ORDER BY vs.display_order ASC
        """,
        new MapSqlParameterSource().addValue("showtimeId", showtimeId).addValue("venueId", venueId),
        (rs, rowNum) -> mapSection(rs, availableBySection));
  }

  private SeatMapSection mapSection(ResultSet rs, Map<UUID, Integer> availableBySection)
      throws SQLException {
    UUID sectionId = rs.getObject("id", UUID.class);
    SectionKind kind = SectionKind.valueOf(rs.getString("kind"));
    Integer gaCap = (Integer) rs.getObject("ga_capacity");
    Integer soldOrHeld = (Integer) rs.getObject("sold_or_held");
    Integer gaRemaining = null;
    int availableCount;
    if (kind == SectionKind.GENERAL_ADMISSION && gaCap != null) {
      int used = soldOrHeld == null ? 0 : soldOrHeld;
      gaRemaining = Math.max(0, gaCap - used);
      availableCount = gaRemaining;
    } else {
      availableCount = availableBySection.getOrDefault(sectionId, 0);
    }
    return new SeatMapSection(
        sectionId,
        rs.getString("name"),
        rs.getString("tier_type"),
        kind,
        rs.getLong("base_price_minor_units"),
        rs.getString("currency"),
        rs.getString("color_hex"),
        rs.getInt("display_order"),
        gaCap,
        gaRemaining,
        availableCount);
  }

  private List<SeatMapItem> fetchSeats(UUID showtimeId, UUID currentUserId, Instant now) {
    return jdbc.query(
        """
        SELECT ss.id AS show_seat_id,
               s.id AS seat_id,
               s.section_id,
               s.row_label,
               s.seat_number,
               s.seat_type,
               s.grid_x,
               s.grid_y,
               ss.current_price_minor_units,
               ss.status,
               ss.locked_by_user_id,
               ss.locked_until
        FROM show_seats ss
        JOIN seats s ON s.id = ss.seat_id
        JOIN venue_sections vs ON vs.id = s.section_id
        WHERE ss.showtime_id = :showtimeId
        ORDER BY vs.display_order ASC, s.grid_y ASC, s.grid_x ASC
        """,
        Map.of("showtimeId", showtimeId),
        (rs, rowNum) ->
            new SeatMapItem(
                rs.getObject("show_seat_id", UUID.class),
                rs.getObject("seat_id", UUID.class),
                rs.getObject("section_id", UUID.class),
                rs.getString("row_label"),
                rs.getString("seat_number"),
                SeatType.valueOf(rs.getString("seat_type")),
                rs.getInt("grid_x"),
                rs.getInt("grid_y"),
                rs.getLong("current_price_minor_units"),
                resolveSeatStatus(
                    rs.getString("status"),
                    rs.getObject("locked_by_user_id", UUID.class),
                    rs.getTimestamp("locked_until"),
                    currentUserId,
                    now)));
  }

  private SeatStatusView resolveSeatStatus(
      String dbStatus,
      UUID lockedByUserId,
      Timestamp lockedUntilTs,
      UUID currentUserId,
      Instant now) {
    return switch (dbStatus) {
      case "BOOKED" -> SeatStatusView.BOOKED;
      case "BLOCKED" -> SeatStatusView.BLOCKED;
      case "LOCKED" -> {
        Instant lockedUntil = lockedUntilTs == null ? null : lockedUntilTs.toInstant();
        if (lockedUntil == null || !lockedUntil.isAfter(now)) {
          yield SeatStatusView.AVAILABLE;
        }
        if (currentUserId != null && currentUserId.equals(lockedByUserId)) {
          yield SeatStatusView.MINE_LOCKED;
        }
        yield SeatStatusView.LOCKED;
      }
      default -> SeatStatusView.AVAILABLE;
    };
  }
}
