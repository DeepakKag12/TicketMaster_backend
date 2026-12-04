package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.DeliveryModels.EventAnalytics;
import com.showpass.domain.model.DeliveryModels.EventCreateInput;
import com.showpass.domain.model.DeliveryModels.EventUpdateInput;
import com.showpass.domain.model.DeliveryModels.OrganizerEventSummary;
import com.showpass.domain.model.DeliveryModels.OrganizerProfile;
import com.showpass.domain.model.DeliveryModels.OrganizerVenueView;
import com.showpass.domain.model.DeliveryModels.SectionAnalyticsRow;
import com.showpass.domain.model.DeliveryModels.SectionCreateInput;
import com.showpass.domain.model.DeliveryModels.ShowtimeAnalyticsRow;
import com.showpass.domain.model.DeliveryModels.ShowtimeCreateInput;
import com.showpass.domain.model.DeliveryModels.VenueCreateInput;
import com.showpass.domain.model.SectionKind;
import com.showpass.domain.port.OrganizerStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** JDBC adapter for Organizer Studio CRUD, showtime seat materialization, and analytics. */
@Repository
public class JdbcOrganizerStoreAdapter implements OrganizerStore {

  private final JdbcTemplate jdbc;

  public JdbcOrganizerStoreAdapter(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public OrganizerProfile getOrCreateProfile(UUID userId) {
    List<OrganizerProfile> existing = findProfile(userId);
    if (!existing.isEmpty()) {
      return existing.getFirst();
    }
    jdbc.update(
        """
        INSERT INTO organizer_profiles (user_id, display_name, support_email, verification_status)
        SELECT id, full_name, email, 'APPROVED'
        FROM users WHERE id = ?
        ON CONFLICT (user_id) DO NOTHING
        """,
        userId);
    return findProfile(userId).stream()
        .findFirst()
        .orElseThrow(
            () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Organizer user not found."));
  }

  @Override
  public OrganizerProfile upsertProfile(
      UUID userId, String displayName, String supportEmail, String gstin) {
    getOrCreateProfile(userId);
    jdbc.update(
        """
        UPDATE organizer_profiles
        SET display_name = ?, support_email = ?, gstin = ?, updated_at = NOW()
        WHERE user_id = ?
        """,
        displayName.trim(),
        supportEmail.trim(),
        gstin == null || gstin.isBlank() ? null : gstin.trim().toUpperCase(),
        userId);
    return findProfile(userId).getFirst();
  }

  private List<OrganizerProfile> findProfile(UUID userId) {
    return jdbc.query(
        """
        SELECT user_id, display_name, support_email, gstin, verification_status, created_at, updated_at
        FROM organizer_profiles
        WHERE user_id = ?
        """,
        (rs, rowNum) ->
            new OrganizerProfile(
                rs.getObject("user_id", UUID.class),
                rs.getString("display_name"),
                rs.getString("support_email"),
                rs.getString("gstin"),
                rs.getString("verification_status"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant()),
        userId);
  }

  @Override
  public List<OrganizerVenueView> listVenues() {
    return jdbc.query(
        """
        SELECT v.id, v.city_id, c.name AS city_name, v.name, v.slug, v.address, v.total_capacity,
               COUNT(vs.id) AS section_count
        FROM venues v
        JOIN cities c ON c.id = v.city_id
        LEFT JOIN venue_sections vs ON vs.venue_id = v.id
        GROUP BY v.id, v.city_id, c.name, v.name, v.slug, v.address, v.total_capacity
        ORDER BY v.name ASC
        """,
        (rs, rowNum) ->
            new OrganizerVenueView(
                rs.getObject("id", UUID.class),
                rs.getObject("city_id", UUID.class),
                rs.getString("city_name"),
                rs.getString("name"),
                rs.getString("slug"),
                rs.getString("address"),
                rs.getInt("total_capacity"),
                rs.getInt("section_count")));
  }

  @Override
  @Transactional
  public OrganizerVenueView createVenue(VenueCreateInput input) {
    UUID venueId = UUID.randomUUID();
    String slug = slugify(input.name()) + "-" + venueId.toString().substring(0, 6);
    int totalCapacity = 0;
    for (SectionCreateInput sec : input.sections()) {
      if (sec.kind() == SectionKind.GENERAL_ADMISSION) {
        totalCapacity += Math.max(1, sec.gaCapacity());
      } else {
        totalCapacity += Math.max(1, sec.rows()) * Math.max(1, sec.seatsPerRow());
      }
    }

    jdbc.update(
        """
        INSERT INTO venues (id, city_id, name, slug, address, latitude, longitude, timezone, parking_info, accessibility_info, total_capacity)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        venueId,
        input.cityId(),
        input.name().trim(),
        slug,
        input.address().trim(),
        input.latitude(),
        input.longitude(),
        input.timezone() == null || input.timezone().isBlank() ? "Asia/Kolkata" : input.timezone(),
        input.parkingInfo(),
        input.accessibilityInfo(),
        totalCapacity);

    int order = 1;
    for (SectionCreateInput sec : input.sections()) {
      UUID sectionId = UUID.randomUUID();
      String tierType =
          sec.kind() == SectionKind.GENERAL_ADMISSION
              ? "GENERAL"
              : (order == 1 ? "VIP" : order == 2 ? "GOLD" : "SILVER");
      String colorHex =
          sec.colorHex() == null || sec.colorHex().isBlank()
              ? (sec.kind() == SectionKind.GENERAL_ADMISSION ? "#0EA5E9" : "#E11D48")
              : sec.colorHex();
      Integer gaCap =
          sec.kind() == SectionKind.GENERAL_ADMISSION ? Math.max(1, sec.gaCapacity()) : null;
      jdbc.update(
          """
          INSERT INTO venue_sections (id, venue_id, name, tier_type, base_price_minor_units, currency, color_hex, display_order, kind, ga_capacity)
          VALUES (?, ?, ?, ?, ?, 'INR', ?, ?, ?, ?)
          """,
          sectionId,
          venueId,
          sec.name().trim(),
          tierType,
          Math.max(10000L, sec.defaultPriceMinor()),
          colorHex,
          order++,
          sec.kind().name(),
          gaCap);

      if (sec.kind() == SectionKind.RESERVED) {
        int rows = Math.max(1, sec.rows());
        int cols = Math.max(1, sec.seatsPerRow());
        for (int r = 0; r < rows; r++) {
          String rowLabel = String.valueOf((char) ('A' + (r % 26)));
          for (int c = 1; c <= cols; c++) {
            String seatType = (r == 0 && c <= 2) ? "WHEELCHAIR" : "REGULAR";
            jdbc.update(
                """
                INSERT INTO seats (id, section_id, row_label, seat_number, seat_type, grid_x, grid_y)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                sectionId,
                rowLabel,
                String.valueOf(c),
                seatType,
                c * 34,
                r * 34);
          }
        }
      }
    }

    String cityName =
        jdbc.queryForObject("SELECT name FROM cities WHERE id = ?", String.class, input.cityId());
    return new OrganizerVenueView(
        venueId,
        input.cityId(),
        cityName,
        input.name().trim(),
        slug,
        input.address().trim(),
        totalCapacity,
        input.sections().size());
  }

  @Override
  public List<OrganizerEventSummary> listEvents(UUID organizerId, boolean includeAll) {
    String where = includeAll ? " " : " WHERE e.organizer_id = ? ";
    String sql =
        """
        SELECT e.id, e.slug, e.title, e.category, e.status, e.moderation_status,
               e.is_high_demand, e.on_sale_at,
               COUNT(DISTINCT st.id) AS showtime_count,
               COUNT(DISTINCT t.id) FILTER (WHERE t.status IN ('ACTIVE', 'USED', 'TRANSFER_PENDING', 'RESALE_LISTED')) AS tickets_sold,
               COALESCE(SUM(DISTINCT o.grand_total_minor) FILTER (WHERE o.status = 'CONFIRMED'), 0) AS gross_revenue_minor
        FROM events e
        LEFT JOIN showtimes st ON st.event_id = e.id
        LEFT JOIN tickets t ON t.showtime_id = st.id
        LEFT JOIN orders o ON o.id = t.order_id
        """
            + where
            + """
        GROUP BY e.id, e.slug, e.title, e.category, e.status, e.moderation_status, e.is_high_demand, e.on_sale_at, e.created_at
        ORDER BY e.created_at DESC
        """;
    return includeAll
        ? jdbc.query(sql, this::mapEventSummary)
        : jdbc.query(sql, this::mapEventSummary, organizerId);
  }

  private OrganizerEventSummary mapEventSummary(java.sql.ResultSet rs, int rowNum)
      throws java.sql.SQLException {
    Timestamp onSale = rs.getTimestamp("on_sale_at");
    return new OrganizerEventSummary(
        rs.getObject("id", UUID.class),
        rs.getString("slug"),
        rs.getString("title"),
        rs.getString("category"),
        rs.getString("status"),
        rs.getString("moderation_status"),
        rs.getBoolean("is_high_demand"),
        onSale == null ? null : onSale.toInstant(),
        rs.getInt("showtime_count"),
        rs.getLong("tickets_sold"),
        rs.getLong("gross_revenue_minor"));
  }

  @Override
  @Transactional
  public UUID createEvent(UUID organizerId, EventCreateInput input) {
    OrganizerProfile profile = getOrCreateProfile(organizerId);
    if ("SUSPENDED".equals(profile.verificationStatus())) {
      throw new DomainException(
          ErrorCode.ORGANIZER_SUSPENDED,
          "Your organizer account is suspended from publishing events.");
    }
    UUID eventId = UUID.randomUUID();
    String slug = slugify(input.title()) + "-" + eventId.toString().substring(0, 6);
    String poster =
        input.posterUrl() == null || input.posterUrl().isBlank()
            ? "https://images.unsplash.com/photo-1501281668745-f7f57925c3b4?auto=format&fit=crop&w=800&q=80"
            : input.posterUrl().trim();
    String banner =
        input.bannerUrl() == null || input.bannerUrl().isBlank()
            ? poster
            : input.bannerUrl().trim();

    jdbc.update(
        """
        INSERT INTO events (
            id, organizer_id, title, slug, description, category, genre, language, duration_mins,
            age_rating, poster_url, banner_url, is_high_demand, ticket_limit_per_order,
            info, please_note, accessibility_info, popularity_score, on_sale_at, status
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 100, ?, 'ON_SALE')
        """,
        eventId,
        organizerId,
        input.title().trim(),
        slug,
        input.description().trim(),
        input.category().name(),
        input.genre().trim(),
        input.language().trim(),
        Math.max(15, input.durationMins()),
        input.ageRating(),
        poster,
        banner,
        input.highDemand(),
        Math.max(1, Math.min(10, input.ticketLimitPerOrder())),
        input.info(),
        input.pleaseNote(),
        input.accessibilityInfo(),
        input.onSaleAt() == null
            ? Timestamp.from(Instant.now())
            : Timestamp.from(input.onSaleAt()));
    return eventId;
  }

  @Override
  public void updateEvent(UUID eventId, UUID actorId, boolean isAdmin, EventUpdateInput input) {
    assertCanManageEvent(eventId, actorId, isAdmin);
    jdbc.update(
        """
        UPDATE events
        SET title = COALESCE(?, title),
            description = COALESCE(?, description),
            poster_url = COALESCE(?, poster_url),
            banner_url = COALESCE(?, banner_url),
            is_high_demand = COALESCE(?, is_high_demand),
            ticket_limit_per_order = COALESCE(?, ticket_limit_per_order),
            on_sale_at = COALESCE(?, on_sale_at),
            status = COALESCE(?, status),
            info = COALESCE(?, info),
            please_note = COALESCE(?, please_note),
            updated_at = NOW()
        WHERE id = ?
        """,
        input.title(),
        input.description(),
        input.posterUrl(),
        input.bannerUrl(),
        input.highDemand(),
        input.ticketLimitPerOrder(),
        input.onSaleAt() == null ? null : Timestamp.from(input.onSaleAt()),
        input.status() == null ? null : input.status().name(),
        input.info(),
        input.pleaseNote(),
        eventId);
  }

  @Override
  @Transactional
  public UUID createShowtime(
      UUID eventId, UUID actorId, boolean isAdmin, ShowtimeCreateInput input) {
    assertCanManageEvent(eventId, actorId, isAdmin);

    Integer gaCap =
        jdbc.queryForObject(
            """
            SELECT COALESCE(SUM(ga_capacity), 0)
            FROM venue_sections
            WHERE venue_id = ? AND kind = 'GENERAL_ADMISSION'
            """,
            Integer.class,
            input.venueId());
    int gaAvailable = gaCap == null ? 0 : gaCap;

    UUID showtimeId = UUID.randomUUID();
    Instant startsAt = input.startsAt();
    Instant endsAt = input.endsAt() == null ? startsAt.plusSeconds(7200) : input.endsAt();
    Instant bookingOpens = input.doorsOpenAt() == null ? Instant.now() : input.doorsOpenAt();

    jdbc.update(
        """
        INSERT INTO showtimes (id, event_id, venue_id, start_time, end_time, booking_opens_at, dynamic_pricing_enabled, status, ga_available_count)
        VALUES (?, ?, ?, ?, ?, ?, FALSE, 'ON_SALE', ?)
        """,
        showtimeId,
        eventId,
        input.venueId(),
        Timestamp.from(startsAt),
        Timestamp.from(endsAt),
        Timestamp.from(bookingOpens),
        gaAvailable);

    // Materialize show_seats from physical seats of the venue
    jdbc.update(
        """
        INSERT INTO show_seats (id, showtime_id, seat_id, status, current_price_minor_units, currency, version)
        SELECT gen_random_uuid(), ?, s.id, 'AVAILABLE',
               CASE WHEN ? > 0 THEN ? ELSE vs.base_price_minor_units END,
               'INR', 0
        FROM seats s
        JOIN venue_sections vs ON vs.id = s.section_id
        WHERE vs.venue_id = ?
        """,
        showtimeId,
        input.basePriceMinor(),
        input.basePriceMinor(),
        input.venueId());

    return showtimeId;
  }

  @Override
  public EventAnalytics getEventAnalytics(UUID eventId, UUID actorId, boolean isAdmin) {
    assertCanManageEvent(eventId, actorId, isAdmin);
    String eventTitle =
        jdbc.queryForObject("SELECT title FROM events WHERE id = ?", String.class, eventId);

    List<ShowtimeAnalyticsRow> showtimes =
        jdbc.query(
            """
            SELECT st.id, st.start_time, v.name AS venue_name,
                   COUNT(ss.id) + st.ga_available_count AS total_seats,
                   COUNT(ss.id) FILTER (WHERE ss.status = 'BOOKED') AS sold_seats,
                   COUNT(ss.id) FILTER (WHERE ss.status = 'LOCKED') AS held_seats,
                   (SELECT COUNT(*) FROM tickets t WHERE t.showtime_id = st.id AND t.status = 'USED') AS checked_in_count,
                   COALESCE((SELECT SUM(o.grand_total_minor) FROM orders o WHERE o.showtime_id = st.id AND o.status = 'CONFIRMED'), 0) AS gross_revenue_minor
            FROM showtimes st
            JOIN venues v ON v.id = st.venue_id
            LEFT JOIN show_seats ss ON ss.showtime_id = st.id
            WHERE st.event_id = ?
            GROUP BY st.id, st.start_time, v.name, st.ga_available_count
            ORDER BY st.start_time ASC
            """,
            (rs, rowNum) ->
                new ShowtimeAnalyticsRow(
                    rs.getObject("id", UUID.class),
                    rs.getTimestamp("start_time").toInstant(),
                    rs.getString("venue_name"),
                    rs.getLong("total_seats"),
                    rs.getLong("sold_seats"),
                    rs.getLong("held_seats"),
                    rs.getLong("checked_in_count"),
                    rs.getLong("gross_revenue_minor")),
            eventId);

    List<SectionAnalyticsRow> sections =
        jdbc.query(
            """
            SELECT vs.name, vs.kind,
                   COALESCE(COUNT(ss.id), 0) + COALESCE(MAX(vs.ga_capacity), 0) AS total_seats,
                   COUNT(ss.id) FILTER (WHERE ss.status = 'BOOKED') AS sold_seats,
                   COALESCE(SUM(ss.current_price_minor_units) FILTER (WHERE ss.status = 'BOOKED'), 0) AS revenue_minor
            FROM showtimes st
            JOIN venue_sections vs ON vs.venue_id = st.venue_id
            LEFT JOIN seats s ON s.section_id = vs.id
            LEFT JOIN show_seats ss ON ss.showtime_id = st.id AND ss.seat_id = s.id
            WHERE st.event_id = ?
            GROUP BY vs.id, vs.name, vs.kind, vs.display_order
            ORDER BY vs.display_order ASC
            """,
            (rs, rowNum) ->
                new SectionAnalyticsRow(
                    rs.getString("name"),
                    rs.getString("kind"),
                    rs.getLong("total_seats"),
                    rs.getLong("sold_seats"),
                    rs.getLong("revenue_minor")),
            eventId);

    long totalCapacity = showtimes.stream().mapToLong(ShowtimeAnalyticsRow::totalSeats).sum();
    long ticketsSold =
        jdbc.queryForObject(
            """
            SELECT COUNT(*) FROM tickets t
            JOIN showtimes st ON st.id = t.showtime_id
            WHERE st.event_id = ? AND t.status IN ('ACTIVE', 'USED', 'TRANSFER_PENDING', 'RESALE_LISTED')
            """,
            Long.class,
            eventId);
    long activeHolds = showtimes.stream().mapToLong(ShowtimeAnalyticsRow::heldSeats).sum();
    long checkedIn = showtimes.stream().mapToLong(ShowtimeAnalyticsRow::checkedInCount).sum();
    long gross = showtimes.stream().mapToLong(ShowtimeAnalyticsRow::grossRevenueMinor).sum();
    long net = Math.round(gross * 0.88);

    return new EventAnalytics(
        eventId,
        eventTitle,
        totalCapacity,
        ticketsSold,
        activeHolds,
        checkedIn,
        gross,
        net,
        showtimes,
        sections);
  }

  @Override
  public String exportEventCsv(UUID eventId, UUID actorId, boolean isAdmin) {
    assertCanManageEvent(eventId, actorId, isAdmin);
    List<String> rows =
        jdbc.query(
            """
            SELECT o.order_number, t.ticket_code, COALESCE(u.email, o.contact_email) AS attendee_email,
                   t.section_name, COALESCE(t.row_label, 'GA') AS row_label,
                   COALESCE(t.seat_number, '-') AS seat_number, t.face_value_minor, t.status,
                   COALESCE(t.used_at::text, '') AS used_at
            FROM tickets t
            JOIN orders o ON o.id = t.order_id
            JOIN showtimes st ON st.id = t.showtime_id
            LEFT JOIN users u ON u.id = t.owner_user_id
            WHERE st.event_id = ?
            ORDER BY o.created_at DESC, t.ticket_code ASC
            """,
            (rs, rowNum) ->
                String.join(
                    ",",
                    csvEscape(rs.getString("order_number")),
                    csvEscape(rs.getString("ticket_code")),
                    csvEscape(rs.getString("attendee_email")),
                    csvEscape(rs.getString("section_name")),
                    csvEscape(rs.getString("row_label")),
                    csvEscape(rs.getString("seat_number")),
                    String.valueOf(rs.getLong("face_value_minor") / 100.0),
                    csvEscape(rs.getString("status")),
                    csvEscape(rs.getString("used_at"))),
            eventId);
    StringBuilder sb =
        new StringBuilder(
            "order_number,ticket_code,attendee_email,section,row,seat,face_value_inr,status,checked_in_at\n");
    for (String row : rows) {
      sb.append(row).append('\n');
    }
    return sb.toString();
  }

  @Override
  public Optional<UUID> findEventOwner(UUID eventId) {
    List<UUID> owners =
        jdbc.queryForList("SELECT organizer_id FROM events WHERE id = ?", UUID.class, eventId);
    return owners.isEmpty() ? Optional.empty() : Optional.of(owners.getFirst());
  }

  private void assertCanManageEvent(UUID eventId, UUID actorId, boolean isAdmin) {
    UUID ownerId =
        findEventOwner(eventId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Event not found."));
    if (!isAdmin && !ownerId.equals(actorId)) {
      throw new DomainException(
          ErrorCode.FORBIDDEN, "You do not have permission to manage this event.");
    }
  }

  private static String slugify(String raw) {
    String clean = raw.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    return clean.isBlank() ? "item" : clean.substring(0, Math.min(clean.length(), 60));
  }

  private static String csvEscape(String v) {
    if (v == null) {
      return "";
    }
    if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
      return "\"" + v.replace("\"", "\"\"") + "\"";
    }
    return v;
  }
}
