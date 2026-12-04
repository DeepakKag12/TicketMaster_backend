package com.showpass.domain.port;

import com.showpass.domain.model.DeliveryModels.EventStaffAssignment;
import com.showpass.domain.model.DeliveryModels.GateManifestTicket;
import com.showpass.domain.model.DeliveryModels.GateVerifyResult;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port for event staff assignments, atomic gate verification, and offline manifests. */
public interface GateStore {

  List<EventStaffAssignment> listStaffForEvent(UUID eventId);

  EventStaffAssignment assignStaffByEmail(
      UUID eventId, String email, String staffRole, UUID assignedBy);

  void removeStaff(UUID eventId, UUID userId);

  boolean hasGateAccess(UUID eventId, UUID userId, boolean isAdmin);

  Optional<TicketLookup> findTicketByCode(String ticketCode);

  Optional<TicketLookup> findTicketById(UUID ticketId);

  GateVerifyResult atomicCheckIn(
      UUID showtimeId,
      UUID ticketId,
      UUID scannerUserId,
      String clientScanId,
      String qrSnippet,
      boolean qrSignatureValid,
      boolean qrExpired);

  void logRejectedScan(
      UUID eventId,
      UUID showtimeId,
      UUID ticketId,
      UUID scannerUserId,
      String resultStatus,
      String clientScanId,
      String qrSnippet);

  List<GateManifestTicket> loadEventManifestTickets(UUID eventId);

  String findEventTitle(UUID eventId);

  record TicketLookup(
      UUID ticketId,
      UUID eventId,
      UUID showtimeId,
      String ticketCode,
      String qrSecret,
      String sectionName,
      String rowLabel,
      String seatNumber,
      String attendeeName,
      String status,
      java.time.Instant usedAt) {}
}
