package com.showpass.application.usecase.orders;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderItemRecord;
import com.showpass.domain.model.OrderModels.OrderStatus;
import com.showpass.domain.model.OrderModels.PaymentStatus;
import com.showpass.domain.model.OrderModels.RefundDecision;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.NotificationOutboxPort;
import com.showpass.domain.port.OrderStore;
import com.showpass.domain.port.PaymentGateway;
import com.showpass.domain.port.RefundPolicy;
import com.showpass.domain.port.SeatInventory;
import com.showpass.domain.port.TicketStore;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Policy-driven order refund (fan self-service or organizer event cancellation). */
@Service
public class RefundOrderUseCase {

  private final OrderStore orderStore;
  private final TicketStore ticketStore;
  private final SeatInventory seatInventory;
  private final PaymentGateway paymentGateway;
  private final RefundPolicy refundPolicy;
  private final NotificationOutboxPort notificationOutbox;
  private final Authorizer authorizer;
  private final Clock clock;

  public RefundOrderUseCase(
      OrderStore orderStore,
      TicketStore ticketStore,
      SeatInventory seatInventory,
      PaymentGateway paymentGateway,
      RefundPolicy refundPolicy,
      NotificationOutboxPort notificationOutbox,
      Authorizer authorizer,
      Clock clock) {
    this.orderStore = orderStore;
    this.ticketStore = ticketStore;
    this.seatInventory = seatInventory;
    this.paymentGateway = paymentGateway;
    this.refundPolicy = refundPolicy;
    this.notificationOutbox = notificationOutbox;
    this.authorizer = authorizer;
    this.clock = clock;
  }

  @Transactional
  public OrderDetail refundForFan(UUID orderId) {
    OrderDetail order =
        orderStore
            .findOrderDetail(orderId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Order not found."));
    authorizer.requireOwnershipOrAdmin(order.userId());

    var policy =
        seatInventory
            .findShowtimePolicy(order.showtimeId())
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found."));

    Instant now = clock.now();
    RefundDecision decision = refundPolicy.evaluate(order, policy.eventStatus().name(), now);
    if (!decision.eligible()) {
      throw new DomainException(ErrorCode.REFUND_WINDOW_CLOSED, decision.reason());
    }

    return executeRefund(order, decision, false, now);
  }

  @Transactional
  public void refundFullForCancellation(UUID orderId) {
    orderStore
        .findOrderDetail(orderId)
        .filter(o -> o.status() == OrderStatus.CONFIRMED)
        .ifPresent(
            order -> {
              RefundDecision decision =
                  new RefundDecision(
                      true,
                      order.grandTotalMinorUnits(),
                      true,
                      "Full automatic refund for cancelled event.");
              executeRefund(order, decision, true, clock.now());
            });
  }

  private OrderDetail executeRefund(
      OrderDetail order, RefundDecision decision, boolean eventCancelled, Instant now) {
    if (order.paymentIntentId() != null) {
      paymentGateway.refundPayment(
          order.paymentIntentId(), decision.refundAmountMinor(), "ref-" + order.id());
      orderStore.updatePaymentStatus(
          order.paymentIntentId(),
          decision.fullRefund() ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED,
          decision.refundAmountMinor(),
          null,
          now);
    }

    OrderStatus nextStatus =
        decision.fullRefund() ? OrderStatus.REFUNDED : OrderStatus.PARTIALLY_REFUNDED;
    orderStore.transitionOrderStatus(order.id(), OrderStatus.CONFIRMED, nextStatus, now);
    ticketStore.refundTicketsForOrder(order.id());

    List<UUID> showSeatIds =
        order.items().stream().map(OrderItemRecord::showSeatId).filter(id -> id != null).toList();
    if (!showSeatIds.isEmpty()) {
      seatInventory.releaseBookedSeats(order.showtimeId(), showSeatIds);
    }
    for (OrderItemRecord item : order.items()) {
      if (item.showSeatId() == null) {
        seatInventory.releaseGeneralAdmission(
            order.showtimeId(), item.sectionId(), item.quantity());
      }
    }
    seatInventory.incrementAvailabilityVersion(order.showtimeId());

    String formatted = "₹" + String.format("%.2f", decision.refundAmountMinor() / 100.0);
    notificationOutbox.enqueue(
        order.userId(),
        order.contactEmail(),
        eventCancelled ? "EVENT_CANCELLED" : "REFUND_ISSUED",
        eventCancelled
            ? "Event Cancelled & Refunded — " + order.eventTitle()
            : "Refund Processed — Order " + order.orderNumber(),
        Map.of(
            "orderNumber", order.orderNumber(),
            "eventTitle", order.eventTitle(),
            "refundFormatted", formatted,
            "reason", decision.reason()));

    return orderStore.findOrderDetail(order.id()).orElse(order);
  }
}
