package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.model.PricingModels.PriceQuote;
import com.showpass.domain.model.SeatHoldModels.ExpiredHoldCandidate;
import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.model.SeatHoldModels.StoredHoldRecord;
import com.showpass.domain.port.SeatHoldStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC persistence adapter for seat_holds and hold_items. */
@Repository
public class JdbcSeatHoldStoreAdapter implements SeatHoldStore {

  private final NamedParameterJdbcTemplate jdbc;

  public JdbcSeatHoldStoreAdapter(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public UUID createHold(
      String holdToken,
      UUID userId,
      UUID showtimeId,
      boolean splitWarning,
      Instant expiresAt,
      String deviceFingerprint,
      PriceQuote priceQuote,
      List<HeldItemView> items) {
    long dynamicAdj = priceQuote != null ? priceQuote.dynamicAdjustmentMinorUnits() : 0L;
    long fees = priceQuote != null ? priceQuote.totalFeesMinorUnits() : 0L;
    long discount = priceQuote != null ? priceQuote.discountMinorUnits() : 0L;
    long tax = priceQuote != null ? priceQuote.taxMinorUnits() : 0L;
    long total = priceQuote != null ? priceQuote.grandTotalMinorUnits() : 0L;
    String promoCode = priceQuote != null ? priceQuote.promoCode() : null;

    UUID holdId =
        jdbc.queryForObject(
            """
            INSERT INTO seat_holds (
                hold_token, user_id, showtime_id, status, split_warning, expires_at,
                device_fingerprint, dynamic_adjustment_minor, fees_minor, discount_minor,
                tax_minor, total_minor, promo_code)
            VALUES (
                :holdToken, :userId, :showtimeId, 'ACTIVE', :splitWarning, :expiresAt,
                :deviceFingerprint, :dynamicAdj, :fees, :discount, :tax, :total, :promoCode)
            RETURNING id
            """,
            new MapSqlParameterSource()
                .addValue("holdToken", holdToken)
                .addValue("userId", userId)
                .addValue("showtimeId", showtimeId)
                .addValue("splitWarning", splitWarning)
                .addValue("expiresAt", Timestamp.from(expiresAt))
                .addValue("deviceFingerprint", deviceFingerprint)
                .addValue("dynamicAdj", dynamicAdj)
                .addValue("fees", fees)
                .addValue("discount", discount)
                .addValue("tax", tax)
                .addValue("total", total)
                .addValue("promoCode", promoCode),
            UUID.class);

    if (items != null && !items.isEmpty()) {
      MapSqlParameterSource[] batch =
          items.stream()
              .map(
                  item ->
                      new MapSqlParameterSource()
                          .addValue("holdId", holdId)
                          .addValue("showSeatId", item.showSeatId())
                          .addValue("sectionId", item.sectionId())
                          .addValue("quantity", item.quantity())
                          .addValue("unitPrice", item.unitPriceMinorUnits())
                          .addValue("currency", item.currency()))
              .toArray(MapSqlParameterSource[]::new);

      jdbc.batchUpdate(
          """
          INSERT INTO hold_items (hold_id, show_seat_id, section_id, quantity, unit_price_minor_units, currency)
          VALUES (:holdId, :showSeatId, :sectionId, :quantity, :unitPrice, :currency)
          """,
          batch);
    }
    return holdId;
  }

  @Override
  public void updateHoldQuote(UUID holdId, PriceQuote priceQuote) {
    jdbc.update(
        """
        UPDATE seat_holds
        SET dynamic_adjustment_minor = :dynamicAdj,
            fees_minor = :fees,
            discount_minor = :discount,
            tax_minor = :tax,
            total_minor = :total,
            promo_code = :promoCode
        WHERE id = :holdId
        """,
        new MapSqlParameterSource()
            .addValue("holdId", holdId)
            .addValue("dynamicAdj", priceQuote.dynamicAdjustmentMinorUnits())
            .addValue("fees", priceQuote.totalFeesMinorUnits())
            .addValue("discount", priceQuote.discountMinorUnits())
            .addValue("tax", priceQuote.taxMinorUnits())
            .addValue("total", priceQuote.grandTotalMinorUnits())
            .addValue("promoCode", priceQuote.promoCode()));
  }

  @Override
  public Optional<StoredHoldRecord> findByToken(String holdToken) {
    List<HoldHeader> headers =
        jdbc.query(
            """
            SELECT sh.id, sh.hold_token, sh.user_id, sh.showtime_id, st.event_id,
                   sh.status, sh.split_warning, sh.expires_at, sh.promo_code
            FROM seat_holds sh
            JOIN showtimes st ON st.id = sh.showtime_id
            WHERE sh.hold_token = :holdToken
            """,
            Map.of("holdToken", holdToken),
            (rs, rowNum) -> mapHeader(rs));
    if (headers.isEmpty()) {
      return Optional.empty();
    }
    HoldHeader h = headers.get(0);
    return Optional.of(toRecord(h, fetchItems(h.id())));
  }

  @Override
  public Optional<StoredHoldRecord> findActiveByUserAndShowtime(
      UUID userId, UUID showtimeId, Instant now) {
    List<HoldHeader> headers =
        jdbc.query(
            """
            SELECT sh.id, sh.hold_token, sh.user_id, sh.showtime_id, st.event_id,
                   sh.status, sh.split_warning, sh.expires_at, sh.promo_code
            FROM seat_holds sh
            JOIN showtimes st ON st.id = sh.showtime_id
            WHERE sh.user_id = :userId
              AND sh.showtime_id = :showtimeId
              AND sh.status = 'ACTIVE'
              AND sh.expires_at > :now
            ORDER BY sh.created_at DESC
            LIMIT 1
            """,
            Map.of("userId", userId, "showtimeId", showtimeId, "now", Timestamp.from(now)),
            (rs, rowNum) -> mapHeader(rs));
    if (headers.isEmpty()) {
      return Optional.empty();
    }
    HoldHeader h = headers.get(0);
    return Optional.of(toRecord(h, fetchItems(h.id())));
  }

  @Override
  public boolean transitionStatus(
      UUID holdId, HoldStatus expectedCurrent, HoldStatus nextStatus, Instant now) {
    int updated =
        jdbc.update(
            """
            UPDATE seat_holds
            SET status = :nextStatus,
                updated_at = :now
            WHERE id = :holdId
              AND status = :expectedCurrent
            """,
            Map.of(
                "holdId",
                holdId,
                "expectedCurrent",
                expectedCurrent.name(),
                "nextStatus",
                nextStatus.name(),
                "now",
                Timestamp.from(now)));
    return updated == 1;
  }

  @Override
  public List<ExpiredHoldCandidate> lockExpiredActiveHolds(Instant now, int batchSize) {
    return jdbc.query(
        """
        SELECT id, hold_token, user_id, showtime_id
        FROM seat_holds
        WHERE status = 'ACTIVE' AND expires_at <= :now
        ORDER BY expires_at ASC
        LIMIT :limit
        FOR UPDATE SKIP LOCKED
        """,
        Map.of("now", Timestamp.from(now), "limit", Math.max(1, batchSize)),
        (rs, rowNum) ->
            new ExpiredHoldCandidate(
                rs.getObject("id", UUID.class),
                rs.getString("hold_token"),
                rs.getObject("user_id", UUID.class),
                rs.getObject("showtime_id", UUID.class)));
  }

  private record HoldHeader(
      UUID id,
      String holdToken,
      UUID userId,
      UUID showtimeId,
      UUID eventId,
      HoldStatus status,
      boolean splitWarning,
      Instant expiresAt,
      String promoCode) {}

  private HoldHeader mapHeader(java.sql.ResultSet rs) throws java.sql.SQLException {
    return new HoldHeader(
        rs.getObject("id", UUID.class),
        rs.getString("hold_token"),
        rs.getObject("user_id", UUID.class),
        rs.getObject("showtime_id", UUID.class),
        rs.getObject("event_id", UUID.class),
        HoldStatus.valueOf(rs.getString("status")),
        rs.getBoolean("split_warning"),
        rs.getTimestamp("expires_at").toInstant(),
        rs.getString("promo_code"));
  }

  private StoredHoldRecord toRecord(HoldHeader h, List<HeldItemView> items) {
    return new StoredHoldRecord(
        h.id(),
        h.holdToken(),
        h.userId(),
        h.showtimeId(),
        h.eventId(),
        h.status(),
        h.splitWarning(),
        h.expiresAt(),
        h.promoCode(),
        items);
  }

  private List<HeldItemView> fetchItems(UUID holdId) {
    return jdbc.query(
        """
        SELECT hi.show_seat_id,
               ss.seat_id,
               hi.section_id,
               vs.name AS section_name,
               s.row_label,
               s.seat_number,
               hi.quantity,
               hi.unit_price_minor_units,
               hi.currency
        FROM hold_items hi
        JOIN venue_sections vs ON vs.id = hi.section_id
        LEFT JOIN show_seats ss ON ss.id = hi.show_seat_id
        LEFT JOIN seats s ON s.id = ss.seat_id
        WHERE hi.hold_id = :holdId
        ORDER BY vs.display_order ASC, s.grid_y ASC, s.grid_x ASC
        """,
        Map.of("holdId", holdId),
        (rs, rowNum) ->
            new HeldItemView(
                rs.getObject("show_seat_id", UUID.class),
                rs.getObject("seat_id", UUID.class),
                rs.getObject("section_id", UUID.class),
                rs.getString("section_name"),
                rs.getString("row_label"),
                rs.getString("seat_number"),
                rs.getInt("quantity"),
                rs.getLong("unit_price_minor_units"),
                rs.getString("currency")));
  }
}
