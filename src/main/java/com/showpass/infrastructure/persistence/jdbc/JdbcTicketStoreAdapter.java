package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.model.OrderModels.ResaleListingView;
import com.showpass.domain.model.OrderModels.ResaleStatus;
import com.showpass.domain.model.OrderModels.TicketSecretRow;
import com.showpass.domain.model.OrderModels.TicketStatus;
import com.showpass.domain.model.OrderModels.TicketTransferView;
import com.showpass.domain.model.OrderModels.TicketView;
import com.showpass.domain.model.OrderModels.TransferStatus;
import com.showpass.domain.port.TicketStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC adapter for digital tickets, transfers, and capped resale listings. */
@Repository
public class JdbcTicketStoreAdapter implements TicketStore {

  private final NamedParameterJdbcTemplate jdbc;

  public JdbcTicketStoreAdapter(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void issueTickets(List<IssueTicketCommand> commands) {
    if (commands.isEmpty()) {
      return;
    }
    MapSqlParameterSource[] batch =
        commands.stream()
            .map(
                c ->
                    new MapSqlParameterSource()
                        .addValue("orderId", c.orderId())
                        .addValue("orderItemId", c.orderItemId())
                        .addValue("ownerUserId", c.ownerUserId())
                        .addValue("showtimeId", c.showtimeId())
                        .addValue("showSeatId", c.showSeatId())
                        .addValue("sectionId", c.sectionId())
                        .addValue("sectionName", c.sectionName())
                        .addValue("rowLabel", c.rowLabel())
                        .addValue("seatNumber", c.seatNumber())
                        .addValue("quantity", c.quantity())
                        .addValue("faceValue", c.faceValueMinor())
                        .addValue("currency", c.currency())
                        .addValue("ticketCode", c.ticketCode())
                        .addValue("qrSecret", c.qrSecret()))
            .toArray(MapSqlParameterSource[]::new);

    jdbc.batchUpdate(
        """
        INSERT INTO tickets (
            order_id, order_item_id, owner_user_id, showtime_id, show_seat_id,
            section_id, section_name, row_label, seat_number, quantity,
            face_value_minor, currency, ticket_code, qr_secret, status)
        VALUES (
            :orderId, :orderItemId, :ownerUserId, :showtimeId, :showSeatId,
            :sectionId, :sectionName, :rowLabel, :seatNumber, :quantity,
            :faceValue, :currency, :ticketCode, :qrSecret, 'ACTIVE')
        """,
        batch);
  }

  @Override
  public List<TicketView> findTicketsForOwner(UUID ownerUserId) {
    return jdbc.query(
        baseTicketSelect()
            + " WHERE t.owner_user_id = :ownerId ORDER BY st.start_time ASC, t.issued_at DESC",
        Map.of("ownerId", ownerUserId),
        this::mapTicketView);
  }

  @Override
  public Optional<TicketView> findTicketView(UUID ticketId) {
    List<TicketView> rows =
        jdbc.query(
            baseTicketSelect() + " WHERE t.id = :ticketId",
            Map.of("ticketId", ticketId),
            this::mapTicketView);
    return rows.stream().findFirst();
  }

  @Override
  public Optional<TicketSecretRow> findTicketSecret(UUID ticketId) {
    List<TicketSecretRow> rows =
        jdbc.query(
            """
            SELECT t.id, t.order_id, t.owner_user_id, t.showtime_id, st.event_id,
                   t.ticket_code, t.qr_secret, t.status, t.face_value_minor, t.currency
            FROM tickets t
            JOIN showtimes st ON st.id = t.showtime_id
            WHERE t.id = :ticketId
            """,
            Map.of("ticketId", ticketId),
            (rs, rowNum) ->
                new TicketSecretRow(
                    rs.getObject("id", UUID.class),
                    rs.getObject("order_id", UUID.class),
                    rs.getObject("owner_user_id", UUID.class),
                    rs.getObject("showtime_id", UUID.class),
                    rs.getObject("event_id", UUID.class),
                    rs.getString("ticket_code"),
                    rs.getString("qr_secret"),
                    TicketStatus.valueOf(rs.getString("status")),
                    rs.getLong("face_value_minor"),
                    rs.getString("currency")));
    return rows.stream().findFirst();
  }

  @Override
  public boolean transitionTicketStatus(UUID ticketId, TicketStatus expected, TicketStatus next) {
    int updated =
        jdbc.update(
            "UPDATE tickets SET status = :next WHERE id = :id AND status = :expected",
            Map.of("id", ticketId, "expected", expected.name(), "next", next.name()));
    return updated > 0;
  }

  @Override
  public void refundTicketsForOrder(UUID orderId) {
    jdbc.update(
        "UPDATE tickets SET status = 'REFUNDED' WHERE order_id = :orderId AND status IN ('ACTIVE', 'TRANSFER_PENDING', 'RESALE_LISTED')",
        Map.of("orderId", orderId));
  }

  @Override
  public UUID createTransfer(
      UUID ticketId, UUID fromUserId, String toEmail, String token, Instant expiresAt) {
    return jdbc.queryForObject(
        """
        INSERT INTO ticket_transfers (ticket_id, from_user_id, to_email, transfer_token, status, expires_at)
        VALUES (:ticketId, :fromUserId, :toEmail, :token, 'PENDING', :expiresAt)
        RETURNING id
        """,
        new MapSqlParameterSource()
            .addValue("ticketId", ticketId)
            .addValue("fromUserId", fromUserId)
            .addValue("toEmail", toEmail)
            .addValue("token", token)
            .addValue("expiresAt", Timestamp.from(expiresAt)),
        UUID.class);
  }

  @Override
  public Optional<TicketTransferView> findTransferByToken(String token) {
    List<TicketTransferView> rows =
        jdbc.query(
            """
            SELECT id, ticket_id, from_user_id, to_email, transfer_token, status, expires_at
            FROM ticket_transfers
            WHERE transfer_token = :token
            """,
            Map.of("token", token),
            this::mapTransfer);
    return rows.stream().findFirst();
  }

  @Override
  public Optional<TicketTransferView> findTransferById(UUID transferId) {
    List<TicketTransferView> rows =
        jdbc.query(
            """
            SELECT id, ticket_id, from_user_id, to_email, transfer_token, status, expires_at
            FROM ticket_transfers
            WHERE id = :id
            """,
            Map.of("id", transferId),
            this::mapTransfer);
    return rows.stream().findFirst();
  }

  @Override
  public boolean acceptTransfer(
      UUID transferId, UUID ticketId, UUID newOwnerUserId, String newQrSecret, Instant now) {
    int trUpdated =
        jdbc.update(
            """
            UPDATE ticket_transfers
            SET status = 'ACCEPTED', accepted_by_user_id = :newOwner, updated_at = :now
            WHERE id = :transferId AND status = 'PENDING' AND expires_at > :now
            """,
            new MapSqlParameterSource()
                .addValue("transferId", transferId)
                .addValue("newOwner", newOwnerUserId)
                .addValue("now", Timestamp.from(now)));
    if (trUpdated == 0) {
      return false;
    }
    jdbc.update(
        """
        UPDATE tickets
        SET owner_user_id = :newOwner,
            qr_secret = :qrSecret,
            status = 'ACTIVE'
        WHERE id = :ticketId
        """,
        Map.of("newOwner", newOwnerUserId, "qrSecret", newQrSecret, "ticketId", ticketId));
    return true;
  }

  @Override
  public boolean cancelTransfer(UUID transferId, UUID ticketId) {
    int updated =
        jdbc.update(
            "UPDATE ticket_transfers SET status = 'CANCELLED', updated_at = NOW() WHERE id = :id AND status = 'PENDING'",
            Map.of("id", transferId));
    if (updated == 0) {
      return false;
    }
    jdbc.update(
        "UPDATE tickets SET status = 'ACTIVE' WHERE id = :ticketId AND status = 'TRANSFER_PENDING'",
        Map.of("ticketId", ticketId));
    return true;
  }

  @Override
  public UUID createResaleListing(
      UUID ticketId,
      UUID sellerUserId,
      UUID showtimeId,
      UUID eventId,
      long originalFaceValueMinor,
      long askingPriceMinor,
      long platformFeeMinor,
      long buyerTotalMinor,
      String currency) {
    return jdbc.queryForObject(
        """
        INSERT INTO resale_listings (
            ticket_id, seller_user_id, showtime_id, event_id, original_face_value_minor,
            asking_price_minor, platform_fee_minor, buyer_total_minor, currency, status)
        VALUES (
            :ticketId, :sellerId, :showtimeId, :eventId, :faceValue,
            :askingPrice, :platformFee, :buyerTotal, :currency, 'ACTIVE')
        RETURNING id
        """,
        new MapSqlParameterSource()
            .addValue("ticketId", ticketId)
            .addValue("sellerId", sellerUserId)
            .addValue("showtimeId", showtimeId)
            .addValue("eventId", eventId)
            .addValue("faceValue", originalFaceValueMinor)
            .addValue("askingPrice", askingPriceMinor)
            .addValue("platformFee", platformFeeMinor)
            .addValue("buyerTotal", buyerTotalMinor)
            .addValue("currency", currency),
        UUID.class);
  }

  @Override
  public List<ResaleListingView> findActiveResaleListings(UUID eventId, UUID viewerUserId) {
    String filter = eventId != null ? " AND rl.event_id = :eventId " : "";
    MapSqlParameterSource params =
        new MapSqlParameterSource().addValue("eventId", eventId).addValue("viewerId", viewerUserId);
    return jdbc.query(
        baseResaleSelect()
            + " WHERE rl.status = 'ACTIVE' "
            + filter
            + " ORDER BY rl.created_at DESC",
        params,
        this::mapResale);
  }

  @Override
  public Optional<ResaleListingView> findResaleListing(UUID listingId, UUID viewerUserId) {
    MapSqlParameterSource params =
        new MapSqlParameterSource()
            .addValue("listingId", listingId)
            .addValue("viewerId", viewerUserId);
    List<ResaleListingView> rows =
        jdbc.query(baseResaleSelect() + " WHERE rl.id = :listingId", params, this::mapResale);
    return rows.stream().findFirst();
  }

  @Override
  public boolean cancelResaleListing(UUID listingId, UUID ticketId) {
    int updated =
        jdbc.update(
            "UPDATE resale_listings SET status = 'CANCELLED' WHERE id = :id AND status = 'ACTIVE'",
            Map.of("id", listingId));
    if (updated == 0) {
      return false;
    }
    jdbc.update(
        "UPDATE tickets SET status = 'ACTIVE' WHERE id = :ticketId AND status = 'RESALE_LISTED'",
        Map.of("ticketId", ticketId));
    return true;
  }

  @Override
  public boolean completeResalePurchase(
      UUID listingId, UUID ticketId, UUID buyerUserId, String newQrSecret, Instant soldAt) {
    int updated =
        jdbc.update(
            """
            UPDATE resale_listings
            SET status = 'SOLD', buyer_user_id = :buyerId, sold_at = :soldAt
            WHERE id = :listingId AND status = 'ACTIVE'
            """,
            new MapSqlParameterSource()
                .addValue("listingId", listingId)
                .addValue("buyerId", buyerUserId)
                .addValue("soldAt", Timestamp.from(soldAt)));
    if (updated == 0) {
      return false;
    }
    jdbc.update(
        """
        UPDATE tickets
        SET owner_user_id = :buyerId,
            qr_secret = :qrSecret,
            status = 'ACTIVE'
        WHERE id = :ticketId
        """,
        Map.of("buyerId", buyerUserId, "qrSecret", newQrSecret, "ticketId", ticketId));
    return true;
  }

  private static String baseTicketSelect() {
    return """
        SELECT t.id, t.order_id, t.owner_user_id, t.ticket_code, t.status, t.showtime_id,
               st.event_id, e.title AS event_title, e.slug AS event_slug, e.status AS event_status,
               v.name AS venue_name, c.name AS city_name, st.start_time AS showtime_start,
               t.section_name, t.row_label, t.seat_number, t.quantity, t.face_value_minor, t.currency,
               (st.start_time >= NOW() AND t.status IN ('ACTIVE', 'TRANSFER_PENDING', 'RESALE_LISTED')) AS is_upcoming,
               tr.id AS pending_transfer_id, tr.transfer_token AS pending_transfer_token,
               rl.id AS active_resale_listing_id
        FROM tickets t
        JOIN showtimes st ON st.id = t.showtime_id
        JOIN events e ON e.id = st.event_id
        JOIN venues v ON v.id = st.venue_id
        JOIN cities c ON c.id = v.city_id
        LEFT JOIN ticket_transfers tr ON tr.ticket_id = t.id AND tr.status = 'PENDING'
        LEFT JOIN resale_listings rl ON rl.ticket_id = t.id AND rl.status = 'ACTIVE'
        """;
  }

  private TicketView mapTicketView(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
    return new TicketView(
        rs.getObject("id", UUID.class),
        rs.getObject("order_id", UUID.class),
        rs.getObject("owner_user_id", UUID.class),
        rs.getString("ticket_code"),
        TicketStatus.valueOf(rs.getString("status")),
        rs.getObject("showtime_id", UUID.class),
        rs.getObject("event_id", UUID.class),
        rs.getString("event_title"),
        rs.getString("event_slug"),
        rs.getString("event_status"),
        rs.getString("venue_name"),
        rs.getString("city_name"),
        rs.getTimestamp("showtime_start").toInstant(),
        rs.getString("section_name"),
        rs.getString("row_label"),
        rs.getString("seat_number"),
        rs.getInt("quantity"),
        rs.getLong("face_value_minor"),
        rs.getString("currency"),
        rs.getBoolean("is_upcoming"),
        rs.getObject("pending_transfer_id", UUID.class),
        rs.getString("pending_transfer_token"),
        rs.getObject("active_resale_listing_id", UUID.class));
  }

  private TicketTransferView mapTransfer(java.sql.ResultSet rs, int rowNum)
      throws java.sql.SQLException {
    return new TicketTransferView(
        rs.getObject("id", UUID.class),
        rs.getObject("ticket_id", UUID.class),
        rs.getObject("from_user_id", UUID.class),
        rs.getString("to_email"),
        rs.getString("transfer_token"),
        TransferStatus.valueOf(rs.getString("status")),
        rs.getTimestamp("expires_at").toInstant());
  }

  private static String baseResaleSelect() {
    return """
        SELECT rl.id, rl.ticket_id, rl.seller_user_id, rl.event_id,
               e.title AS event_title, v.name AS venue_name, st.start_time AS showtime_start,
               t.section_name, t.row_label, t.seat_number,
               rl.original_face_value_minor, rl.asking_price_minor,
               rl.platform_fee_minor, rl.buyer_total_minor, rl.currency, rl.status,
               u.full_name AS seller_name,
               (CAST(:viewerId AS uuid) IS NOT NULL AND rl.seller_user_id = CAST(:viewerId AS uuid)) AS is_mine
        FROM resale_listings rl
        JOIN tickets t ON t.id = rl.ticket_id
        JOIN showtimes st ON st.id = rl.showtime_id
        JOIN events e ON e.id = rl.event_id
        JOIN venues v ON v.id = st.venue_id
        JOIN users u ON u.id = rl.seller_user_id
        """;
  }

  private ResaleListingView mapResale(java.sql.ResultSet rs, int rowNum)
      throws java.sql.SQLException {
    return new ResaleListingView(
        rs.getObject("id", UUID.class),
        rs.getObject("ticket_id", UUID.class),
        rs.getObject("seller_user_id", UUID.class),
        rs.getObject("event_id", UUID.class),
        rs.getString("event_title"),
        rs.getString("venue_name"),
        rs.getTimestamp("showtime_start").toInstant(),
        rs.getString("section_name"),
        rs.getString("row_label"),
        rs.getString("seat_number"),
        rs.getLong("original_face_value_minor"),
        rs.getLong("asking_price_minor"),
        rs.getLong("platform_fee_minor"),
        rs.getLong("buyer_total_minor"),
        rs.getString("currency"),
        ResaleStatus.valueOf(rs.getString("status")),
        rs.getString("seller_name"),
        rs.getBoolean("is_mine"));
  }
}
