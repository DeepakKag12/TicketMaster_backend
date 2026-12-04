package com.showpass.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Domain records for Phase 5 Organizer Studio, Presales, Gate Scanner, and Admin Audit. */
public final class DeliveryModels {

  private DeliveryModels() {}

  public record OrganizerProfile(
      UUID userId,
      String displayName,
      String supportEmail,
      String gstin,
      String verificationStatus,
      Instant createdAt,
      Instant updatedAt) {}

  public record SectionCreateInput(
      String name,
      SectionKind kind,
      int rows,
      int seatsPerRow,
      int gaCapacity,
      long defaultPriceMinor,
      String colorHex) {}

  public record VenueCreateInput(
      UUID cityId,
      String name,
      String address,
      double latitude,
      double longitude,
      String timezone,
      String parkingInfo,
      String accessibilityInfo,
      List<SectionCreateInput> sections) {}

  public record OrganizerVenueView(
      UUID id,
      UUID cityId,
      String cityName,
      String name,
      String slug,
      String address,
      int totalCapacity,
      int sectionCount) {}

  public record EventCreateInput(
      String title,
      String description,
      EventCategory category,
      String genre,
      String language,
      int durationMins,
      String ageRating,
      String posterUrl,
      String bannerUrl,
      boolean highDemand,
      int ticketLimitPerOrder,
      Instant onSaleAt,
      String info,
      String pleaseNote,
      String accessibilityInfo) {}

  public record EventUpdateInput(
      String title,
      String description,
      String posterUrl,
      String bannerUrl,
      Boolean highDemand,
      Integer ticketLimitPerOrder,
      Instant onSaleAt,
      EventStatus status,
      String info,
      String pleaseNote) {}

  public record ShowtimeCreateInput(
      UUID venueId,
      Instant startsAt,
      Instant endsAt,
      Instant doorsOpenAt,
      long basePriceMinor,
      String formatTag,
      String languageTag) {}

  public record OrganizerEventSummary(
      UUID id,
      String slug,
      String title,
      String category,
      String status,
      String moderationStatus,
      boolean highDemand,
      Instant onSaleAt,
      int showtimeCount,
      long ticketsSold,
      long grossRevenueMinor) {}

  public record ShowtimeAnalyticsRow(
      UUID showtimeId,
      Instant startsAt,
      String venueName,
      long totalSeats,
      long soldSeats,
      long heldSeats,
      long checkedInCount,
      long grossRevenueMinor) {}

  public record SectionAnalyticsRow(
      String sectionName, String kind, long totalSeats, long soldSeats, long revenueMinor) {}

  public record EventAnalytics(
      UUID eventId,
      String eventTitle,
      long totalCapacity,
      long ticketsSold,
      long activeHolds,
      long checkedInCount,
      long grossRevenueMinor,
      long netRevenueMinor,
      List<ShowtimeAnalyticsRow> showtimes,
      List<SectionAnalyticsRow> sections) {}

  public record PresaleStage(
      UUID id,
      UUID eventId,
      String name,
      String stageType,
      Instant startsAt,
      Instant endsAt,
      Integer ticketLimitOverride,
      int sortOrder,
      List<PresaleCode> codes) {}

  public record PresaleCode(
      UUID id, UUID stageId, String code, int maxUses, int usesCount, int perUserLimit) {}

  public record PresaleValidationResult(
      boolean valid,
      UUID stageId,
      UUID codeId,
      String stageName,
      Integer ticketLimitOverride,
      String message) {}

  public record EventSaleStatus(
      UUID eventId,
      String state,
      Instant onSaleAt,
      Instant nextWindowStartsAt,
      String activePresaleName,
      boolean presaleCodeRequired,
      Integer activeTicketLimit) {}

  public record EventStaffAssignment(
      UUID id,
      UUID eventId,
      UUID userId,
      String email,
      String fullName,
      String staffRole,
      Instant createdAt) {}

  public record GateVerifyResult(
      String status,
      UUID ticketId,
      String ticketCode,
      String sectionName,
      String rowLabel,
      String seatNumber,
      String attendeeName,
      Instant checkedInAt,
      String message) {}

  public record GateManifestTicket(
      UUID ticketId,
      String ticketCode,
      UUID showtimeId,
      String qrSecret,
      String sectionName,
      String rowLabel,
      String seatNumber,
      String attendeeName,
      String status) {}

  public record GateManifest(
      UUID eventId,
      String eventTitle,
      Instant generatedAt,
      String manifestSignature,
      List<GateManifestTicket> tickets) {}

  public record OfflineScanItem(
      String clientScanId, UUID showtimeId, String qrPayload, Instant scannedAt) {}

  public record OfflineSyncItemResult(String clientScanId, String status, String message) {}

  public record AdminOverview(
      long totalUsers,
      long totalOrganizers,
      long pendingOrganizers,
      long totalEvents,
      long suspendedEvents,
      long totalOrders,
      long grossGmvMinor,
      long totalAuditLogs) {}

  public record AdminOrganizerRow(
      UUID userId,
      String fullName,
      String email,
      String displayName,
      String supportEmail,
      String gstin,
      String verificationStatus,
      long eventCount,
      Instant createdAt) {}

  public record AdminEventRow(
      UUID id,
      String slug,
      String title,
      String organizerEmail,
      String category,
      String status,
      String moderationStatus,
      Instant createdAt) {}

  public record AuditLogRow(
      UUID id,
      UUID actorId,
      String actorEmail,
      String action,
      String targetType,
      UUID targetId,
      String metadataJson,
      String ipAddress,
      Instant createdAt) {}
}
