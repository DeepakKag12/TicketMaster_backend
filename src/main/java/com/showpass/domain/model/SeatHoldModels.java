package com.showpass.domain.model;

import com.showpass.domain.model.CatalogModels.ShowtimeSlot;
import com.showpass.domain.model.PricingModels.PriceQuote;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Domain models and read/write projections for seat maps, holds, concurrency, and live sync. */
public final class SeatHoldModels {

  private SeatHoldModels() {}

  public enum SeatSelectionMode {
    MANUAL,
    BEST_AVAILABLE,
    GENERAL_ADMISSION
  }

  public enum SeatStatusView {
    AVAILABLE,
    LOCKED,
    MINE_LOCKED,
    BOOKED,
    BLOCKED
  }

  public enum HoldStatus {
    ACTIVE,
    RELEASED,
    EXPIRED,
    CONVERTED
  }

  public enum OutboxEventType {
    SEAT_LOCKED,
    SEAT_RELEASED,
    SEAT_BOOKED,
    GA_UPDATED
  }

  public record SeatMapSection(
      UUID id,
      String name,
      String tierType,
      SectionKind kind,
      long basePriceMinorUnits,
      String currency,
      String colorHex,
      int displayOrder,
      Integer gaCapacity,
      Integer gaRemaining,
      int availableCount) {}

  public record SeatMapItem(
      UUID showSeatId,
      UUID seatId,
      UUID sectionId,
      String rowLabel,
      String seatNumber,
      SeatType seatType,
      int gridX,
      int gridY,
      long priceMinorUnits,
      SeatStatusView status) {}

  public record SeatMapShowtimeSummary(
      UUID showtimeId,
      UUID eventId,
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
      int maxSeatsPerOrder,
      boolean isHighDemand,
      List<ShowtimeSlot> siblingShowtimes) {}

  public record HeldItemView(
      UUID showSeatId,
      UUID seatId,
      UUID sectionId,
      String sectionName,
      String rowLabel,
      String seatNumber,
      int quantity,
      long unitPriceMinorUnits,
      String currency) {}

  public record HoldView(
      String holdToken,
      UUID showtimeId,
      UUID eventId,
      HoldStatus status,
      Instant expiresAt,
      long remainingSeconds,
      boolean splitWarning,
      long subtotalMinorUnits,
      String currency,
      PriceQuote priceQuote,
      List<HeldItemView> items) {}

  public record SeatMapView(
      SeatMapShowtimeSummary showtime,
      long availabilityVersion,
      HoldView activeHold,
      List<SeatMapSection> sections,
      List<SeatMapItem> seats) {}

  public record AvailabilitySeatStatus(UUID showSeatId, UUID seatId, SeatStatusView status) {}

  public record AvailabilityGa(UUID sectionId, int remaining) {}

  public record AvailabilitySnapshot(
      UUID showtimeId,
      long availabilityVersion,
      List<AvailabilitySeatStatus> seats,
      List<AvailabilityGa> gaSections) {}

  public record SuggestedAlternative(
      UUID seatId,
      UUID sectionId,
      String sectionName,
      String rowLabel,
      String seatNumber,
      long priceMinorUnits) {}

  public record SeatSelectionCommand(
      UUID showtimeId,
      UUID eventId,
      UUID userId,
      String holdToken,
      Instant now,
      Instant expiresAt,
      SeatSelectionMode mode,
      List<UUID> seatIds,
      UUID sectionId,
      Integer quantity,
      String tierType,
      boolean accessibleOnly,
      boolean allowSplit) {}

  public record ReservedSeatCandidate(
      UUID showSeatId,
      UUID seatId,
      UUID sectionId,
      String sectionName,
      String tierType,
      int tierDisplayOrder,
      String rowLabel,
      String seatNumber,
      SeatType seatType,
      int gridX,
      int gridY,
      long priceMinorUnits,
      String currency) {}

  public record HoldAcquisitionPlan(
      List<HeldItemView> items,
      List<UUID> lockedSeatIds,
      boolean splitWarning,
      OutboxEventType outboxType,
      Integer gaRemaining) {}

  public record ShowtimeSalePolicy(
      UUID showtimeId,
      UUID eventId,
      ShowtimeStatus showtimeStatus,
      EventStatus eventStatus,
      int ticketLimitPerOrder,
      String currency,
      boolean highDemand) {}

  public record StoredHoldRecord(
      UUID holdId,
      String holdToken,
      UUID userId,
      UUID showtimeId,
      UUID eventId,
      HoldStatus status,
      boolean splitWarning,
      Instant expiresAt,
      String promoCode,
      List<HeldItemView> items) {}

  public record ExpiredHoldCandidate(UUID holdId, String holdToken, UUID userId, UUID showtimeId) {}

  public record SeatDeltaItem(
      OutboxEventType type,
      UUID showSeatId,
      UUID seatId,
      UUID sectionId,
      Integer gaRemaining,
      SeatStatusView publicStatus) {}

  public record SeatDeltaBatch(
      UUID showtimeId, long fromVersion, long toVersion, List<SeatDeltaItem> events) {}

  public record IdempotencySnapshot(
      String idempotencyKey,
      UUID userId,
      String requestHash,
      int responseStatus,
      String responseBodyJson) {}

  public record TicketingPolicySettings(
      int seatLockTtlSeconds, int maxSeatsPerOrder, int maxTicketsPerUserPerEvent) {}
}
