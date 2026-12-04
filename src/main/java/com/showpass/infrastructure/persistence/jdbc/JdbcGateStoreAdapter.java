package com.showpass.infrastructure.persistence.jdbc;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.DeliveryModels.EventStaffAssignment;
import com.showpass.domain.model.DeliveryModels.GateManifestTicket;
import com.showpass.domain.model.DeliveryModels.GateVerifyResult;
import com.showpass.domain.port.GateStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** JDBC adapter for event gate staff, atomic ticket check-in, and offline manifests. */
@Repository
public class JdbcGateStoreAdapter implements GateStore {

  private final JdbcTemplate jdbc;

  public JdbcGateStoreAdapter(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<EventStaffAssignment> listStaffForEvent(UUID eventId) {
    return jdbc.query(
        """
        SELECT es.id, es.event_id, es.user_id, u.email, u.full_name, es.staff_role, es.created_at
        FROM event_staff es
        JOIN users u ON u.id = es.user_id
        WHERE es.event_id = ?
        ORDER BY es.created_at DESC
        """,
        (rs, rowNum) ->
            new EventStaffAssignment(
                rs.getObject("id", UUID.class),
                rs.getObject("event_id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getString("email"),
                rs.getString("full_name"),
                rs.getString("staff_role"),
                rs.getTimestamp("created_at").toInstant()),
        eventId);
  }

  @Override
  public EventStaffAssignment assignStaffByEmail(
      UUID eventId, String email, String staffRole, UUID assignedBy) {
    List<UserLookup> users =
        jdbc.query(
            "SELECT id, email, full_name FROM users WHERE LOWER(email) = LOWER(?)",
            (rs, rowNum) ->
                new UserLookup(
                    rs.getObject("id", UUID.class),
                    rs.getString("email"),
                    rs.getString("full_name")),
            email.trim());
    if (users.isEmpty()) {
      throw new DomainException(
          ErrorCode.RESOURCE_NOT_FOUND, "No user account found for email: " + email);
    }
    UserLookup target = users.getFirst();
    String role = "DOOR_MANAGER".equalsIgnoreCase(staffRole) ? "DOOR_MANAGER" : "SCANNER";
    UUID id = UUID.randomUUID();
    jdbc.update(
        """
        INSERT INTO event_staff (id, event_id, user_id, staff_role, assigned_by)
        VALUES (?, ?, ?, ?, ?)
        ON CONFLICT (event_id, user_id) DO UPDATE SET staff_role = EXCLUDED.staff_role
        """,
        id,
        eventId,
        target.id(),
        role,
        assignedBy);

    return new EventStaffAssignment(
        id, eventId, target.id(), target.email(), target.fullName(), role, Instant.now());
  }

  @Override
  public void removeStaff(UUID eventId, UUID userId) {
    jdbc.update("DELETE FROM event_staff WHERE event_id = ? AND user_id = ?", eventId, userId);
  }

  @Override
  public boolean hasGateAccess(UUID eventId, UUID userId, boolean isAdmin) {
    if (isAdmin) {
      return true;
    }
    Integer ownerOrStaff =
        jdbc.queryForObject(
            """
            SELECT CASE
                WHEN EXISTS (SELECT 1 FROM events WHERE id = ? AND organizer_id = ?) THEN 1
                WHEN EXISTS (SELECT 1 FROM event_staff WHERE event_id = ? AND user_id = ?) THEN 1
                ELSE 0
            END
            """,
            Integer.class,
            eventId,
            userId,
            eventId,
            userId);
    return ownerOrStaff != null && ownerOrStaff == 1;
  }

  @Override
  public Optional<TicketLookup> findTicketByCode(String ticketCode) {
    return queryTicket("WHERE UPPER(t.ticket_code) = UPPER(?)", ticketCode.trim());
  }

  @Override
  public Optional<TicketLookup> findTicketById(UUID ticketId) {
    return queryTicket("WHERE t.id = ?", ticketId);
  }

  private Optional<TicketLookup> queryTicket(String whereClause, Object param) {
    List<TicketLookup> rows =
        jdbc.query(
            """
            SELECT t.id, st.event_id, t.showtime_id, t.ticket_code, t.qr_secret,
                   t.section_name, t.row_label, t.seat_number, u.full_name AS attendee_name,
                   t.status, t.used_at
            FROM tickets t
            JOIN showtimes st ON st.id = t.showtime_id
            JOIN users u ON u.id = t.owner_user_id
            """
                + whereClause,
            (rs, rowNum) ->
                new TicketLookup(
                    rs.getObject("id", UUID.class),
                    rs.getObject("event_id", UUID.class),
                    rs.getObject("showtime_id", UUID.class),
                    rs.getString("ticket_code"),
                    rs.getString("qr_secret"),
                    rs.getString("section_name"),
                    rs.getString("row_label"),
                    rs.getString("seat_number"),
                    rs.getString("attendee_name"),
                    rs.getString("status"),
                    rs.getTimestamp("used_at") == null
                        ? null
                        : rs.getTimestamp("used_at").toInstant()),
            param);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
  }

  @Override
  @Transactional
  public GateVerifyResult atomicCheckIn(
      UUID showtimeId,
      UUID ticketId,
      UUID scannerUserId,
      String clientScanId,
      String qrSnippet,
      boolean qrSignatureValid,
      boolean qrExpired) {
    TicketLookup ticket =
        findTicketById(ticketId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Ticket not found."));

    if (!ticket.showtimeId().equals(showtimeId)) {
      logRejectedScan(
          ticket.eventId(),
          showtimeId,
          ticket.ticketId(),
          scannerUserId,
          "WRONG_SHOWTIME",
          clientScanId,
          qrSnippet);
      return new GateVerifyResult(
          "WRONG_SHOWTIME",
          ticket.ticketId(),
          ticket.ticketCode(),
          ticket.sectionName(),
          ticket.rowLabel(),
          ticket.seatNumber(),
          ticket.attendeeName(),
          null,
          "Ticket belongs to a different showtime.");
    }

    if (!qrSignatureValid) {
      String status = qrExpired ? "EXPIRED" : "INVALID";
      logRejectedScan(
          ticket.eventId(),
          showtimeId,
          ticket.ticketId(),
          scannerUserId,
          status,
          clientScanId,
          qrSnippet);
      return new GateVerifyResult(
          status,
          ticket.ticketId(),
          ticket.ticketCode(),
          ticket.sectionName(),
          ticket.rowLabel(),
          ticket.seatNumber(),
          ticket.attendeeName(),
          null,
          qrExpired
              ? "Rotating QR code expired. Ask fan to show live screen."
              : "Invalid QR signature.");
    }

    if ("CANCELLED".equals(ticket.status())
        || "REFUNDED".equals(ticket.status())
        || "TRANSFERRED".equals(ticket.status())) {
      logRejectedScan(
          ticket.eventId(),
          showtimeId,
          ticket.ticketId(),
          scannerUserId,
          "CANCELLED",
          clientScanId,
          qrSnippet);
      return new GateVerifyResult(
          "CANCELLED",
          ticket.ticketId(),
          ticket.ticketCode(),
          ticket.sectionName(),
          ticket.rowLabel(),
          ticket.seatNumber(),
          ticket.attendeeName(),
          null,
          "Ticket is " + ticket.status() + " and no longer valid for entry.");
    }

    Instant now = Instant.now();
    int updated =
        jdbc.update(
            """
            UPDATE tickets
            SET status = 'USED', used_at = ?, checked_in_by = ?
            WHERE id = ? AND status = 'ACTIVE'
            """,
            Timestamp.from(now),
            scannerUserId,
            ticket.ticketId());

    if (updated == 1) {
      insertCheckInLog(
          ticket.eventId(),
          showtimeId,
          ticket.ticketId(),
          scannerUserId,
          "VALID",
          clientScanId,
          qrSnippet,
          now);
      return new GateVerifyResult(
          "VALID",
          ticket.ticketId(),
          ticket.ticketCode(),
          ticket.sectionName(),
          ticket.rowLabel(),
          ticket.seatNumber(),
          ticket.attendeeName(),
          now,
          "Welcome! Entry approved.");
    }

    TicketLookup latest = findTicketById(ticket.ticketId()).orElse(ticket);
    insertCheckInLog(
        ticket.eventId(),
        showtimeId,
        ticket.ticketId(),
        scannerUserId,
        "ALREADY_USED",
        clientScanId,
        qrSnippet,
        now);
    return new GateVerifyResult(
        "ALREADY_USED",
        latest.ticketId(),
        latest.ticketCode(),
        latest.sectionName(),
        latest.rowLabel(),
        latest.seatNumber(),
        latest.attendeeName(),
        latest.usedAt(),
        "Ticket already scanned at " + latest.usedAt());
  }

  @Override
  public void logRejectedScan(
      UUID eventId,
      UUID showtimeId,
      UUID ticketId,
      UUID scannerUserId,
      String resultStatus,
      String clientScanId,
      String qrSnippet) {
    insertCheckInLog(
        eventId,
        showtimeId,
        ticketId,
        scannerUserId,
        resultStatus,
        clientScanId,
        qrSnippet,
        Instant.now());
  }

  private void insertCheckInLog(
      UUID eventId,
      UUID showtimeId,
      UUID ticketId,
      UUID scannerUserId,
      String resultStatus,
      String clientScanId,
      String qrSnippet,
      Instant scannedAt) {
    jdbc.update(
        """
        INSERT INTO check_in_logs (id, event_id, showtime_id, ticket_id, scanned_by, result_status, client_scan_id, qr_code_snippet, scanned_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT (client_scan_id) WHERE client_scan_id IS NOT NULL DO NOTHING
        """,
        UUID.randomUUID(),
        eventId,
        showtimeId,
        ticketId,
        scannerUserId,
        resultStatus,
        clientScanId,
        qrSnippet,
        Timestamp.from(scannedAt));
  }

  @Override
  public List<GateManifestTicket> loadEventManifestTickets(UUID eventId) {
    return jdbc.query(
        """
        SELECT t.id, t.ticket_code, t.showtime_id, t.qr_secret, t.section_name,
               t.row_label, t.seat_number, u.full_name AS attendee_name, t.status
        FROM tickets t
        JOIN showtimes st ON st.id = t.showtime_id
        JOIN users u ON u.id = t.owner_user_id
        WHERE st.event_id = ? AND t.status IN ('ACTIVE', 'USED')
        ORDER BY t.ticket_code ASC
        """,
        (rs, rowNum) ->
            new GateManifestTicket(
                rs.getObject("id", UUID.class),
                rs.getString("ticket_code"),
                rs.getObject("showtime_id", UUID.class),
                rs.getString("qr_secret"),
                rs.getString("section_name"),
                rs.getString("row_label"),
                rs.getString("seat_number"),
                rs.getString("attendee_name"),
                rs.getString("status")),
        eventId);
  }

  @Override
  public String findEventTitle(UUID eventId) {
    List<String> titles =
        jdbc.queryForList("SELECT title FROM events WHERE id = ?", String.class, eventId);
    if (titles.isEmpty()) {
      throw new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Event not found.");
    }
    return titles.getFirst();
  }

  private record UserLookup(UUID id, String email, String fullName) {}
}
