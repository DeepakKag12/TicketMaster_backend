package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderItemRecord;
import com.showpass.domain.model.OrderModels.OrderStatus;
import com.showpass.domain.model.OrderModels.OrderSummary;
import com.showpass.domain.model.OrderModels.PaymentStatus;
import com.showpass.domain.port.OrderStore;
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

/** JDBC adapter for orders, order_items, payments, and webhook dedup. */
@Repository
public class JdbcOrderStoreAdapter implements OrderStore {

  private final NamedParameterJdbcTemplate jdbc;
  private final TicketStore ticketStore;

  public JdbcOrderStoreAdapter(NamedParameterJdbcTemplate jdbc, TicketStore ticketStore) {
    this.jdbc = jdbc;
    this.ticketStore = ticketStore;
  }

  @Override
  public UUID createOrderWithItems(CreateOrderCommand cmd) {
    UUID orderId =
        jdbc.queryForObject(
            """
            INSERT INTO orders (
                order_number, user_id, showtime_id, hold_id, status, currency,
                base_subtotal_minor, dynamic_adjustment_minor, fees_minor, tax_minor,
                discount_minor, grand_total_minor, promo_code, contact_email, contact_phone)
            VALUES (
                :orderNumber, :userId, :showtimeId, :holdId, 'PAYMENT_PENDING', :currency,
                :baseSubtotal, :dynamicAdj, :fees, :tax,
                :discount, :grandTotal, :promoCode, :contactEmail, :contactPhone)
            RETURNING id
            """,
            new MapSqlParameterSource()
                .addValue("orderNumber", cmd.orderNumber())
                .addValue("userId", cmd.userId())
                .addValue("showtimeId", cmd.showtimeId())
                .addValue("holdId", cmd.holdId())
                .addValue("currency", cmd.currency())
                .addValue("baseSubtotal", cmd.baseSubtotalMinor())
                .addValue("dynamicAdj", cmd.dynamicAdjustmentMinor())
                .addValue("fees", cmd.feesMinor())
                .addValue("tax", cmd.taxMinor())
                .addValue("discount", cmd.discountMinor())
                .addValue("grandTotal", cmd.grandTotalMinor())
                .addValue("promoCode", cmd.promoCode())
                .addValue("contactEmail", cmd.contactEmail())
                .addValue("contactPhone", cmd.contactPhone()),
            UUID.class);

    MapSqlParameterSource[] batch =
        cmd.items().stream()
            .map(
                item ->
                    new MapSqlParameterSource()
                        .addValue("orderId", orderId)
                        .addValue("showSeatId", item.showSeatId())
                        .addValue("sectionId", item.sectionId())
                        .addValue("sectionName", item.sectionName())
                        .addValue("rowLabel", item.rowLabel())
                        .addValue("seatNumber", item.seatNumber())
                        .addValue("quantity", item.quantity())
                        .addValue("unitPrice", item.unitPriceMinorUnits())
                        .addValue("currency", item.currency()))
            .toArray(MapSqlParameterSource[]::new);

    jdbc.batchUpdate(
        """
        INSERT INTO order_items (
            order_id, show_seat_id, section_id, section_name, row_label,
            seat_number, quantity, unit_price_minor, currency)
        VALUES (
            :orderId, :showSeatId, :sectionId, :sectionName, :rowLabel,
            :seatNumber, :quantity, :unitPrice, :currency)
        """,
        batch);
    return orderId;
  }

  @Override
  public void attachPaymentIntent(
      UUID orderId,
      String provider,
      String intentId,
      String clientSecret,
      long amountMinor,
      String currency) {
    jdbc.update(
        "UPDATE orders SET payment_intent_id = :intentId, updated_at = NOW() WHERE id = :orderId",
        Map.of("intentId", intentId, "orderId", orderId));
    jdbc.update(
        """
        INSERT INTO payments (order_id, provider, provider_intent_id, client_secret, amount_minor, currency, status)
        VALUES (:orderId, :provider, :intentId, :clientSecret, :amountMinor, :currency, 'PENDING')
        ON CONFLICT (provider_intent_id) DO NOTHING
        """,
        new MapSqlParameterSource()
            .addValue("orderId", orderId)
            .addValue("provider", provider)
            .addValue("intentId", intentId)
            .addValue("clientSecret", clientSecret)
            .addValue("amountMinor", amountMinor)
            .addValue("currency", currency));
  }

  @Override
  public Optional<OrderDetail> findOrderDetail(UUID orderId) {
    List<OrderDetail> rows =
        jdbc.query(
            """
            SELECT o.id, o.order_number, o.user_id, o.status, o.showtime_id, st.event_id,
                   e.title AS event_title, v.name AS venue_name, st.start_time AS showtime_start,
                   o.currency, o.base_subtotal_minor, o.dynamic_adjustment_minor, o.fees_minor,
                   o.tax_minor, o.discount_minor, o.promo_code, o.grand_total_minor,
                   o.contact_email, o.contact_phone, o.payment_intent_id, o.created_at,
                   p.client_secret, COALESCE(p.status, 'PENDING') AS payment_status,
                   COALESCE(p.refunded_amount_minor, 0) AS refunded_amount_minor
            FROM orders o
            JOIN showtimes st ON st.id = o.showtime_id
            JOIN events e ON e.id = st.event_id
            JOIN venues v ON v.id = st.venue_id
            LEFT JOIN payments p ON p.provider_intent_id = o.payment_intent_id
            WHERE o.id = :orderId
            """,
            Map.of("orderId", orderId),
            (rs, rowNum) -> mapDetail(rs));
    return rows.stream().findFirst();
  }

  @Override
  public Optional<OrderDetail> findOrderByPaymentIntentId(String paymentIntentId) {
    List<UUID> ids =
        jdbc.queryForList(
            "SELECT id FROM orders WHERE payment_intent_id = :pi LIMIT 1",
            Map.of("pi", paymentIntentId),
            UUID.class);
    return ids.isEmpty() ? Optional.empty() : findOrderDetail(ids.get(0));
  }

  @Override
  public List<OrderSummary> findOrdersForUser(UUID userId) {
    return jdbc.query(
        """
        SELECT o.id, o.order_number, o.status, o.currency, o.grand_total_minor,
               e.title AS event_title, v.name AS venue_name, st.start_time AS showtime_start,
               o.created_at,
               (SELECT COALESCE(SUM(oi.quantity), 0) FROM order_items oi WHERE oi.order_id = o.id) AS item_count
        FROM orders o
        JOIN showtimes st ON st.id = o.showtime_id
        JOIN events e ON e.id = st.event_id
        JOIN venues v ON v.id = st.venue_id
        WHERE o.user_id = :userId
        ORDER BY o.created_at DESC
        """,
        Map.of("userId", userId),
        (rs, rowNum) ->
            new OrderSummary(
                rs.getObject("id", UUID.class),
                rs.getString("order_number"),
                OrderStatus.valueOf(rs.getString("status")),
                rs.getString("currency"),
                rs.getLong("grand_total_minor"),
                rs.getString("event_title"),
                rs.getString("venue_name"),
                rs.getTimestamp("showtime_start").toInstant(),
                rs.getInt("item_count"),
                rs.getTimestamp("created_at").toInstant()));
  }

  @Override
  public boolean transitionOrderStatus(
      UUID orderId, OrderStatus expected, OrderStatus next, Instant timestamp) {
    String extraSet =
        switch (next) {
          case CONFIRMED -> ", confirmed_at = :ts";
          case CANCELLED, REFUNDED -> ", cancelled_at = COALESCE(cancelled_at, :ts)";
          default -> "";
        };
    int updated =
        jdbc.update(
            "UPDATE orders SET status = :next, updated_at = :ts"
                + extraSet
                + " WHERE id = :orderId AND status = :expected",
            new MapSqlParameterSource()
                .addValue("orderId", orderId)
                .addValue("expected", expected.name())
                .addValue("next", next.name())
                .addValue("ts", Timestamp.from(timestamp)));
    return updated > 0;
  }

  @Override
  public void updatePaymentStatus(
      String paymentIntentId,
      PaymentStatus status,
      long refundedAmountMinor,
      String failureReason,
      Instant now) {
    jdbc.update(
        """
        UPDATE payments
        SET status = :status,
            refunded_amount_minor = GREATEST(refunded_amount_minor, :refunded),
            failure_reason = COALESCE(:reason, failure_reason),
            updated_at = :now
        WHERE provider_intent_id = :intentId
        """,
        new MapSqlParameterSource()
            .addValue("intentId", paymentIntentId)
            .addValue("status", status.name())
            .addValue("refunded", refundedAmountMinor)
            .addValue("reason", failureReason)
            .addValue("now", Timestamp.from(now)));
  }

  @Override
  public boolean recordWebhookEventIfNew(String providerEventId, String eventType) {
    int inserted =
        jdbc.update(
            """
            INSERT INTO payment_webhook_events (provider_event_id, event_type)
            VALUES (:eventId, :eventType)
            ON CONFLICT (provider_event_id) DO NOTHING
            """,
            Map.of("eventId", providerEventId, "eventType", eventType));
    return inserted > 0;
  }

  @Override
  public List<UUID> findConfirmedOrderIdsForEvent(UUID eventId) {
    return jdbc.queryForList(
        """
        SELECT o.id
        FROM orders o
        JOIN showtimes st ON st.id = o.showtime_id
        WHERE st.event_id = :eventId AND o.status = 'CONFIRMED'
        """,
        Map.of("eventId", eventId),
        UUID.class);
  }

  @Override
  public int countConfirmedTicketsForUserEvent(UUID userId, UUID eventId) {
    Integer count =
        jdbc.queryForObject(
            """
            SELECT COALESCE(SUM(oi.quantity), 0)
            FROM order_items oi
            JOIN orders o ON o.id = oi.order_id
            JOIN showtimes st ON st.id = o.showtime_id
            WHERE o.user_id = :userId
              AND st.event_id = :eventId
              AND o.status = 'CONFIRMED'
            """,
            Map.of("userId", userId, "eventId", eventId),
            Integer.class);
    return count == null ? 0 : count;
  }

  private OrderDetail mapDetail(java.sql.ResultSet rs) throws java.sql.SQLException {
    UUID orderId = rs.getObject("id", UUID.class);
    List<OrderItemRecord> items =
        jdbc.query(
            """
            SELECT id, order_id, show_seat_id, section_id, section_name,
                   row_label, seat_number, quantity, unit_price_minor, currency
            FROM order_items
            WHERE order_id = :orderId
            """,
            Map.of("orderId", orderId),
            (irs, rowNum) ->
                new OrderItemRecord(
                    irs.getObject("id", UUID.class),
                    irs.getObject("order_id", UUID.class),
                    irs.getObject("show_seat_id", UUID.class),
                    irs.getObject("section_id", UUID.class),
                    irs.getString("section_name"),
                    irs.getString("row_label"),
                    irs.getString("seat_number"),
                    irs.getInt("quantity"),
                    irs.getLong("unit_price_minor"),
                    irs.getString("currency")));

    var tickets =
        ticketStore.findTicketsForOwner(rs.getObject("user_id", UUID.class)).stream()
            .filter(t -> t.orderId().equals(orderId))
            .toList();

    return new OrderDetail(
        orderId,
        rs.getString("order_number"),
        rs.getObject("user_id", UUID.class),
        OrderStatus.valueOf(rs.getString("status")),
        rs.getObject("showtime_id", UUID.class),
        rs.getObject("event_id", UUID.class),
        rs.getString("event_title"),
        rs.getString("venue_name"),
        rs.getTimestamp("showtime_start").toInstant(),
        rs.getString("currency"),
        rs.getLong("base_subtotal_minor"),
        rs.getLong("dynamic_adjustment_minor"),
        rs.getLong("fees_minor"),
        rs.getLong("tax_minor"),
        rs.getLong("discount_minor"),
        rs.getString("promo_code"),
        rs.getLong("grand_total_minor"),
        rs.getString("contact_email"),
        rs.getString("contact_phone"),
        rs.getString("payment_intent_id"),
        rs.getString("client_secret"),
        PaymentStatus.valueOf(rs.getString("payment_status")),
        rs.getLong("refunded_amount_minor"),
        rs.getTimestamp("created_at").toInstant(),
        items,
        tickets);
  }
}
