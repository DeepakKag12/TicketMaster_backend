package com.showpass.application.usecase.orders;

import com.showpass.application.service.orders.ShowPassTicketIssuer;
import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderItemRecord;
import com.showpass.domain.model.OrderModels.OrderStatus;
import com.showpass.domain.model.OrderModels.PaymentStatus;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.model.SeatHoldModels.OutboxEventType;
import com.showpass.domain.model.SeatHoldModels.SeatDeltaItem;
import com.showpass.domain.model.SeatHoldModels.SeatStatusView;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.NotificationOutboxPort;
import com.showpass.domain.port.OrderStore;
import com.showpass.domain.port.PromoCodePort;
import com.showpass.domain.port.RealtimeOutboxWriter;
import com.showpass.domain.port.SeatHoldStore;
import com.showpass.domain.port.SeatInventory;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Atomically confirms a paid order: transitions order & hold, marks seats BOOKED, issues tickets,
 * records promo redemption, and enqueues outbox events.
 */
@Service
public class ConfirmOrderUseCase {

  private final OrderStore orderStore;
  private final SeatHoldStore seatHoldStore;
  private final SeatInventory seatInventory;
  private final PromoCodePort promoCodePort;
  private final ShowPassTicketIssuer ticketIssuer;
  private final NotificationOutboxPort notificationOutbox;
  private final RealtimeOutboxWriter realtimeOutbox;
  private final Clock clock;

  public ConfirmOrderUseCase(
      OrderStore orderStore,
      SeatHoldStore seatHoldStore,
      SeatInventory seatInventory,
      PromoCodePort promoCodePort,
      ShowPassTicketIssuer ticketIssuer,
      NotificationOutboxPort notificationOutbox,
      RealtimeOutboxWriter realtimeOutbox,
      Clock clock) {
    this.orderStore = orderStore;
    this.seatHoldStore = seatHoldStore;
    this.seatInventory = seatInventory;
    this.promoCodePort = promoCodePort;
    this.ticketIssuer = ticketIssuer;
    this.notificationOutbox = notificationOutbox;
    this.realtimeOutbox = realtimeOutbox;
    this.clock = clock;
  }

  @Transactional
  public OrderDetail confirmByOrderId(UUID orderId) {
    OrderDetail order =
        orderStore
            .findOrderDetail(orderId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Order not found."));

    if (order.status() == OrderStatus.CONFIRMED) {
      return order;
    }

    Instant now = clock.now();
    boolean transitioned =
        orderStore.transitionOrderStatus(
                orderId, OrderStatus.PAYMENT_PENDING, OrderStatus.CONFIRMED, now)
            || orderStore.transitionOrderStatus(
                orderId, OrderStatus.FAILED, OrderStatus.CONFIRMED, now);
    if (!transitioned) {
      return orderStore.findOrderDetail(orderId).orElse(order);
    }

    if (order.paymentIntentId() != null) {
      orderStore.updatePaymentStatus(
          order.paymentIntentId(), PaymentStatus.SUCCEEDED, 0L, null, now);
    }

    seatHoldStore
        .findActiveByUserAndShowtime(order.userId(), order.showtimeId(), now)
        .ifPresent(
            hold ->
                seatHoldStore.transitionStatus(
                    hold.holdId(), HoldStatus.ACTIVE, HoldStatus.CONVERTED, now));

    List<UUID> showSeatIds =
        order.items().stream().map(OrderItemRecord::showSeatId).filter(id -> id != null).toList();
    if (!showSeatIds.isEmpty()) {
      seatInventory.markSeatsBooked(order.showtimeId(), showSeatIds);
      long version = seatInventory.incrementAvailabilityVersion(order.showtimeId());
      List<SeatDeltaItem> deltas =
          showSeatIds.stream()
              .map(
                  ssid ->
                      new SeatDeltaItem(
                          OutboxEventType.SEAT_BOOKED,
                          ssid,
                          null,
                          null,
                          null,
                          SeatStatusView.BOOKED))
              .toList();
      realtimeOutbox.append(order.showtimeId(), version, OutboxEventType.SEAT_BOOKED, deltas);
    }

    if (order.promoCode() != null && !order.promoCode().isBlank()) {
      promoCodePort.recordRedemption(
          order.promoCode(), order.userId(), order.id(), order.discountMinorUnits());
    }

    ticketIssuer.issueForOrder(order);

    notificationOutbox.enqueue(
        order.userId(),
        order.contactEmail(),
        "ORDER_CONFIRMED",
        "Your ShowPass Tickets — Order " + order.orderNumber(),
        Map.of(
            "orderNumber", order.orderNumber(),
            "eventTitle", order.eventTitle(),
            "venueName", order.venueName(),
            "totalFormatted", "₹" + String.format("%.2f", order.grandTotalMinorUnits() / 100.0)));

    return orderStore.findOrderDetail(orderId).orElse(order);
  }

  @Transactional
  public void markPaymentFailed(String paymentIntentId, String reason) {
    Instant now = clock.now();
    orderStore.updatePaymentStatus(paymentIntentId, PaymentStatus.FAILED, 0L, reason, now);
    orderStore
        .findOrderByPaymentIntentId(paymentIntentId)
        .ifPresent(
            order ->
                orderStore.transitionOrderStatus(
                    order.id(), OrderStatus.PAYMENT_PENDING, OrderStatus.FAILED, now));
  }
}
