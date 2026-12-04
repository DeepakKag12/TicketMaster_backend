package com.showpass.application.usecase.orders;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.OrderModels.TicketSecretRow;
import com.showpass.domain.model.OrderModels.TicketStatus;
import com.showpass.domain.model.OrderModels.TicketTransferView;
import com.showpass.domain.model.OrderModels.TicketView;
import com.showpass.domain.model.OrderModels.TransferStatus;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.NotificationOutboxPort;
import com.showpass.domain.port.TicketQrSigner;
import com.showpass.domain.port.TicketStore;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Initiates, accepts, and cancels verified ticket transfers with QR secret rotation. */
@Service
public class TransferTicketUseCase {

  private static final Duration TRANSFER_TTL = Duration.ofHours(48);

  private final TicketStore ticketStore;
  private final TicketQrSigner qrSigner;
  private final NotificationOutboxPort notificationOutbox;
  private final Authorizer authorizer;
  private final Clock clock;
  private final String frontendBaseUrl;

  public TransferTicketUseCase(
      TicketStore ticketStore,
      TicketQrSigner qrSigner,
      NotificationOutboxPort notificationOutbox,
      Authorizer authorizer,
      Clock clock,
      @Value("${showpass.app.frontend-base-url:http://localhost:5173}") String frontendBaseUrl) {
    this.ticketStore = ticketStore;
    this.qrSigner = qrSigner;
    this.notificationOutbox = notificationOutbox;
    this.authorizer = authorizer;
    this.clock = clock;
    this.frontendBaseUrl = frontendBaseUrl;
  }

  @Transactional
  public TicketTransferView initiate(UUID ticketId, String recipientEmail) {
    UUID currentUserId = authorizer.requireCurrentUserId();
    TicketSecretRow ticket =
        ticketStore
            .findTicketSecret(ticketId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Ticket not found."));
    authorizer.requireOwnershipOrAdmin(ticket.ownerUserId());
    if (ticket.status() != TicketStatus.ACTIVE) {
      throw new DomainException(
          ErrorCode.CONFLICT,
          "Only active tickets can be transferred (status: " + ticket.status() + ").");
    }

    if (!ticketStore.transitionTicketStatus(
        ticketId, TicketStatus.ACTIVE, TicketStatus.TRANSFER_PENDING)) {
      throw new DomainException(ErrorCode.CONFLICT, "Ticket is no longer available for transfer.");
    }

    String token = "tr_" + UUID.randomUUID().toString().replace("-", "");
    Instant expiresAt = clock.now().plus(TRANSFER_TTL);
    String normalizedEmail = recipientEmail.trim().toLowerCase();
    UUID transferId =
        ticketStore.createTransfer(ticketId, currentUserId, normalizedEmail, token, expiresAt);

    TicketView view = ticketStore.findTicketView(ticketId).orElse(null);
    String eventTitle = view != null ? view.eventTitle() : "ShowPass Event";
    String seatLabel =
        view != null && view.rowLabel() != null
            ? view.sectionName() + " Row " + view.rowLabel() + " Seat " + view.seatNumber()
            : (view != null ? view.sectionName() : "Ticket");

    notificationOutbox.enqueue(
        currentUserId,
        normalizedEmail,
        "TICKET_TRANSFER",
        "You received a ticket transfer for " + eventTitle,
        Map.of(
            "eventTitle", eventTitle,
            "seatLabel", seatLabel,
            "transferToken", token,
            "acceptUrl", frontendBaseUrl + "/transfers/" + token));

    return ticketStore
        .findTransferById(transferId)
        .orElseThrow(() -> new IllegalStateException("Transfer not persisted"));
  }

  @Transactional
  public TicketView accept(String transferToken) {
    UUID recipientUserId = authorizer.requireCurrentUserId();
    TicketTransferView transfer =
        ticketStore
            .findTransferByToken(transferToken.trim())
            .orElseThrow(
                () ->
                    new DomainException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Transfer invite not found."));

    if (transfer.status() != TransferStatus.PENDING) {
      throw new DomainException(
          ErrorCode.CONFLICT, "This transfer invite has already been " + transfer.status() + ".");
    }
    Instant now = clock.now();
    if (!transfer.expiresAt().isAfter(now)) {
      throw new DomainException(ErrorCode.TRANSFER_EXPIRED, "This transfer invite has expired.");
    }
    if (transfer.fromUserId().equals(recipientUserId)) {
      throw new DomainException(
          ErrorCode.BUSINESS_RULE_VIOLATION, "You cannot accept your own transfer invite.");
    }

    String newSecret = qrSigner.generateSecret();
    boolean ok =
        ticketStore.acceptTransfer(
            transfer.id(), transfer.ticketId(), recipientUserId, newSecret, now);
    if (!ok) {
      throw new DomainException(ErrorCode.CONFLICT, "Transfer invite could not be accepted.");
    }
    return ticketStore
        .findTicketView(transfer.ticketId())
        .orElseThrow(() -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Ticket not found."));
  }

  @Transactional
  public void cancel(UUID transferId) {
    TicketTransferView transfer =
        ticketStore
            .findTransferById(transferId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Transfer not found."));
    authorizer.requireOwnershipOrAdmin(transfer.fromUserId());
    if (!ticketStore.cancelTransfer(transferId, transfer.ticketId())) {
      throw new DomainException(ErrorCode.CONFLICT, "Transfer is no longer pending.");
    }
  }
}
