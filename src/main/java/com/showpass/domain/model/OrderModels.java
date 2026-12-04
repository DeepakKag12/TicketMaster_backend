package com.showpass.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Domain models for checkout orders, payments, tickets, transfers, and capped resale. */
public final class OrderModels {

  private OrderModels() {}

  public enum OrderStatus {
    CREATED,
    PAYMENT_PENDING,
    CONFIRMED,
    FAILED,
    CANCELLED,
    REFUNDED,
    PARTIALLY_REFUNDED
  }

  public enum PaymentStatus {
    PENDING,
    SUCCEEDED,
    FAILED,
    REFUNDED,
    PARTIALLY_REFUNDED
  }

  public enum TicketStatus {
    ACTIVE,
    USED,
    TRANSFER_PENDING,
    TRANSFERRED,
    RESALE_LISTED,
    CANCELLED,
    REFUNDED
  }

  public enum TransferStatus {
    PENDING,
    ACCEPTED,
    CANCELLED,
    EXPIRED
  }

  public enum ResaleStatus {
    ACTIVE,
    SOLD,
    CANCELLED
  }

  public record OrderItemRecord(
      UUID id,
      UUID orderId,
      UUID showSeatId,
      UUID sectionId,
      String sectionName,
      String rowLabel,
      String seatNumber,
      int quantity,
      long unitPriceMinorUnits,
      String currency) {}

  public record OrderSummary(
      UUID id,
      String orderNumber,
      OrderStatus status,
      String currency,
      long grandTotalMinorUnits,
      String eventTitle,
      String venueName,
      Instant showtimeStart,
      int itemCount,
      Instant createdAt) {}

  public record OrderDetail(
      UUID id,
      String orderNumber,
      UUID userId,
      OrderStatus status,
      UUID showtimeId,
      UUID eventId,
      String eventTitle,
      String venueName,
      Instant showtimeStart,
      String currency,
      long baseSubtotalMinorUnits,
      long dynamicAdjustmentMinorUnits,
      long feesMinorUnits,
      long taxMinorUnits,
      long discountMinorUnits,
      String promoCode,
      long grandTotalMinorUnits,
      String contactEmail,
      String contactPhone,
      String paymentIntentId,
      String paymentClientSecret,
      PaymentStatus paymentStatus,
      long refundedAmountMinorUnits,
      Instant createdAt,
      List<OrderItemRecord> items,
      List<TicketView> tickets) {}

  public record TicketView(
      UUID id,
      UUID orderId,
      UUID ownerUserId,
      String ticketCode,
      TicketStatus status,
      UUID showtimeId,
      UUID eventId,
      String eventTitle,
      String eventSlug,
      String eventStatus,
      String venueName,
      String cityName,
      Instant showtimeStart,
      String sectionName,
      String rowLabel,
      String seatNumber,
      int quantity,
      long faceValueMinorUnits,
      String currency,
      boolean isUpcoming,
      UUID pendingTransferId,
      String pendingTransferToken,
      UUID activeResaleListingId) {}

  public record TicketSecretRow(
      UUID id,
      UUID orderId,
      UUID ownerUserId,
      UUID showtimeId,
      UUID eventId,
      String ticketCode,
      String qrSecret,
      TicketStatus status,
      long faceValueMinorUnits,
      String currency) {}

  public record TicketQrPayload(
      UUID ticketId,
      String ticketCode,
      String qrPayload,
      long window,
      Instant expiresAt,
      long ttlSeconds) {}

  public record TicketTransferView(
      UUID id,
      UUID ticketId,
      UUID fromUserId,
      String toEmail,
      String transferToken,
      TransferStatus status,
      Instant expiresAt) {}

  public record ResaleListingView(
      UUID id,
      UUID ticketId,
      UUID sellerUserId,
      UUID eventId,
      String eventTitle,
      String venueName,
      Instant showtimeStart,
      String sectionName,
      String rowLabel,
      String seatNumber,
      long originalFaceValueMinorUnits,
      long askingPriceMinorUnits,
      long platformFeeMinorUnits,
      long buyerTotalMinorUnits,
      String currency,
      ResaleStatus status,
      String sellerName,
      boolean isMine) {}

  public record RefundDecision(
      boolean eligible, long refundAmountMinor, boolean fullRefund, String reason) {}
}
