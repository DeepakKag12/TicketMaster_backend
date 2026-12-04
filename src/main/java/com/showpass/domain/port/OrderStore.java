package com.showpass.domain.port;

import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderItemRecord;
import com.showpass.domain.model.OrderModels.OrderStatus;
import com.showpass.domain.model.OrderModels.OrderSummary;
import com.showpass.domain.model.OrderModels.PaymentStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for orders, order_items, payments, and webhook dedup. */
public interface OrderStore {

  record CreateOrderCommand(
      String orderNumber,
      UUID userId,
      UUID showtimeId,
      UUID holdId,
      String currency,
      long baseSubtotalMinor,
      long dynamicAdjustmentMinor,
      long feesMinor,
      long taxMinor,
      long discountMinor,
      long grandTotalMinor,
      String promoCode,
      String contactEmail,
      String contactPhone,
      List<OrderItemRecord> items) {}

  UUID createOrderWithItems(CreateOrderCommand cmd);

  void attachPaymentIntent(
      UUID orderId,
      String provider,
      String intentId,
      String clientSecret,
      long amountMinor,
      String currency);

  Optional<OrderDetail> findOrderDetail(UUID orderId);

  Optional<OrderDetail> findOrderByPaymentIntentId(String paymentIntentId);

  List<OrderSummary> findOrdersForUser(UUID userId);

  boolean transitionOrderStatus(
      UUID orderId, OrderStatus expected, OrderStatus next, Instant timestamp);

  void updatePaymentStatus(
      String paymentIntentId,
      PaymentStatus status,
      long refundedAmountMinor,
      String failureReason,
      Instant now);

  boolean recordWebhookEventIfNew(String providerEventId, String eventType);

  List<UUID> findConfirmedOrderIdsForEvent(UUID eventId);

  int countConfirmedTicketsForUserEvent(UUID userId, UUID eventId);
}
