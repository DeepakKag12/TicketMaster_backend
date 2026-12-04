package com.showpass.application.usecase.delivery;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.DeliveryModels.GateManifest;
import com.showpass.domain.model.DeliveryModels.GateManifestTicket;
import com.showpass.domain.model.DeliveryModels.GateVerifyResult;
import com.showpass.domain.model.DeliveryModels.OfflineScanItem;
import com.showpass.domain.model.DeliveryModels.OfflineSyncItemResult;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.GateStore;
import com.showpass.domain.port.GateStore.TicketLookup;
import com.showpass.domain.port.TicketQrSigner;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Application service for gate QR verification, offline manifests, and offline scan sync. */
@Service
public class GateScannerService {

  private final Authorizer authorizer;
  private final GateStore gateStore;
  private final TicketQrSigner qrSigner;
  private final Clock clock;
  private final AuditLogger auditLogger;
  private final String manifestSecret;

  public GateScannerService(
      Authorizer authorizer,
      GateStore gateStore,
      TicketQrSigner qrSigner,
      Clock clock,
      AuditLogger auditLogger,
      @Value("${JWT_SIGNING_SECRET:showpass-dev-manifest-secret-key-0123456789}")
          String manifestSecret) {
    this.authorizer = authorizer;
    this.gateStore = gateStore;
    this.qrSigner = qrSigner;
    this.clock = clock;
    this.auditLogger = auditLogger;
    this.manifestSecret = manifestSecret;
  }

  public GateVerifyResult verifyScan(
      UUID showtimeId, String qrOrTicketCode, String clientScanId, boolean manualCodeFallback) {
    UUID scannerId = authorizer.requireCurrentUserId();
    boolean isAdmin = authorizer.hasRole(Role.ADMIN);

    String trimmed = qrOrTicketCode == null ? "" : qrOrTicketCode.trim();
    if (trimmed.isEmpty()) {
      return new GateVerifyResult(
          "INVALID", null, null, null, null, null, null, null, "Empty QR payload.");
    }

    String snippet = trimmed.substring(0, Math.min(48, trimmed.length()));
    Optional<TicketLookup> lookupOpt;
    boolean isRotatingQr = trimmed.startsWith("SP1.");

    if (isRotatingQr) {
      String[] parts = trimmed.split("\\.");
      if (parts.length != 4) {
        return new GateVerifyResult(
            "INVALID", null, null, null, null, null, null, null, "Malformed QR token.");
      }
      UUID ticketId;
      try {
        ticketId = UUID.fromString(parts[1]);
      } catch (IllegalArgumentException ex) {
        return new GateVerifyResult(
            "INVALID", null, null, null, null, null, null, null, "Invalid ticket UUID in QR.");
      }
      lookupOpt = gateStore.findTicketById(ticketId);
    } else if (manualCodeFallback) {
      lookupOpt = gateStore.findTicketByCode(trimmed);
    } else {
      return new GateVerifyResult(
          "INVALID", null, null, null, null, null, null, null, "Unsupported QR payload format.");
    }

    if (lookupOpt.isEmpty()) {
      return new GateVerifyResult(
          "INVALID", null, trimmed, null, null, null, null, null, "Ticket not found.");
    }

    TicketLookup ticket = lookupOpt.get();
    if (!gateStore.hasGateAccess(ticket.eventId(), scannerId, isAdmin)) {
      throw new DomainException(
          ErrorCode.FORBIDDEN, "You are not assigned as gate staff for this event.");
    }

    Instant now = clock.now();
    boolean signatureValid = true;
    boolean expired = false;
    if (isRotatingQr) {
      signatureValid = qrSigner.verifyPayload(trimmed, ticket.ticketId(), ticket.qrSecret(), now);
      if (!signatureValid) {
        // Distinguish expired window vs tampered signature
        String[] parts = trimmed.split("\\.");
        try {
          long payloadWindow = Long.parseLong(parts[2]);
          long currentWindow = now.getEpochSecond() / 15L;
          if (payloadWindow < currentWindow - 1) {
            expired = true;
          }
        } catch (NumberFormatException ignored) {
          // leave expired=false
        }
      }
    }

    GateVerifyResult result =
        gateStore.atomicCheckIn(
            showtimeId,
            ticket.ticketId(),
            scannerId,
            clientScanId,
            snippet,
            signatureValid,
            expired);

    auditLogger.log(
        scannerId,
        "VALID".equals(result.status()) ? "GATE_CHECK_IN_VALID" : "GATE_CHECK_IN_REJECTED",
        "TICKET",
        ticket.ticketId(),
        Map.of("status", result.status(), "showtimeId", showtimeId.toString()),
        null);

    return result;
  }

  public GateManifest getOfflineManifest(UUID eventId) {
    UUID scannerId = authorizer.requireCurrentUserId();
    boolean isAdmin = authorizer.hasRole(Role.ADMIN);
    if (!gateStore.hasGateAccess(eventId, scannerId, isAdmin)) {
      throw new DomainException(
          ErrorCode.FORBIDDEN, "You are not assigned as gate staff for this event.");
    }
    String title = gateStore.findEventTitle(eventId);
    List<GateManifestTicket> tickets = gateStore.loadEventManifestTickets(eventId);
    Instant now = clock.now();
    String sig = signManifest(eventId, tickets.size(), now);
    auditLogger.log(
        scannerId,
        "GATE_MANIFEST_DOWNLOADED",
        "EVENT",
        eventId,
        Map.of("ticketCount", tickets.size()),
        null);
    return new GateManifest(eventId, title, now, sig, tickets);
  }

  public List<OfflineSyncItemResult> syncOfflineScans(List<OfflineScanItem> scans) {
    UUID scannerId = authorizer.requireCurrentUserId();
    List<OfflineSyncItemResult> results = new ArrayList<>();
    for (OfflineScanItem scan : scans) {
      GateVerifyResult res =
          verifyScan(scan.showtimeId(), scan.qrPayload(), scan.clientScanId(), true);
      results.add(new OfflineSyncItemResult(scan.clientScanId(), res.status(), res.message()));
    }
    auditLogger.log(
        scannerId,
        "GATE_OFFLINE_SYNC",
        "GATE_SCANNER",
        scannerId,
        Map.of("count", results.size()),
        null);
    return results;
  }

  private String signManifest(UUID eventId, int count, Instant generatedAt) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(manifestSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      byte[] raw =
          mac.doFinal(
              (eventId + ":" + count + ":" + generatedAt.getEpochSecond())
                  .getBytes(StandardCharsets.UTF_8));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    } catch (Exception ex) {
      return MessageDigest.isEqual(new byte[0], new byte[0]) ? "unsigned" : "unsigned";
    }
  }
}
