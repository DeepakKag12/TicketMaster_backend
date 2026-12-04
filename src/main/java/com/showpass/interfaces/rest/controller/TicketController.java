package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.orders.TransferTicketUseCase;
import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.OrderModels.TicketQrPayload;
import com.showpass.domain.model.OrderModels.TicketSecretRow;
import com.showpass.domain.model.OrderModels.TicketStatus;
import com.showpass.domain.model.OrderModels.TicketTransferView;
import com.showpass.domain.model.OrderModels.TicketView;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.OrderStore;
import com.showpass.domain.port.TicketQrSigner;
import com.showpass.domain.port.TicketRenderer;
import com.showpass.domain.port.TicketStore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Digital ticket wallet, rotating QR, PDF download, and verified transfer endpoints. */
@RestController
public class TicketController {

  private final TicketStore ticketStore;
  private final TicketQrSigner qrSigner;
  private final TicketRenderer ticketRenderer;
  private final TransferTicketUseCase transferUseCase;
  private final OrderStore orderStore;
  private final Authorizer authorizer;
  private final Clock clock;

  public TicketController(
      TicketStore ticketStore,
      TicketQrSigner qrSigner,
      TicketRenderer ticketRenderer,
      TransferTicketUseCase transferUseCase,
      OrderStore orderStore,
      Authorizer authorizer,
      Clock clock) {
    this.ticketStore = ticketStore;
    this.qrSigner = qrSigner;
    this.ticketRenderer = ticketRenderer;
    this.transferUseCase = transferUseCase;
    this.orderStore = orderStore;
    this.authorizer = authorizer;
    this.clock = clock;
  }

  public record InitiateTransferRequest(@NotBlank @Email String recipientEmail) {}

  @GetMapping("/api/v1/tickets")
  public ResponseEntity<List<TicketView>> listMyTickets() {
    UUID userId = authorizer.requireCurrentUserId();
    return ResponseEntity.ok(ticketStore.findTicketsForOwner(userId));
  }

  @GetMapping("/api/v1/tickets/{ticketId}/qr")
  public ResponseEntity<TicketQrPayload> getRotatingQr(@PathVariable UUID ticketId) {
    TicketSecretRow secret =
        ticketStore
            .findTicketSecret(ticketId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Ticket not found."));
    authorizer.requireOwnershipOrAdmin(secret.ownerUserId());
    if (secret.status() != TicketStatus.ACTIVE) {
      throw new DomainException(
          ErrorCode.CONFLICT, "QR pass is only available for ACTIVE tickets.");
    }
    return ResponseEntity.ok(
        qrSigner.generatePayload(secret.id(), secret.ticketCode(), secret.qrSecret(), clock.now()));
  }

  @GetMapping("/api/v1/tickets/{ticketId}/pdf")
  public ResponseEntity<byte[]> downloadPdf(@PathVariable UUID ticketId) {
    TicketView ticket =
        ticketStore
            .findTicketView(ticketId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Ticket not found."));
    authorizer.requireOwnershipOrAdmin(ticket.ownerUserId());
    String orderNumber =
        orderStore
            .findOrderDetail(ticket.orderId())
            .map(o -> o.orderNumber())
            .orElse(ticket.ticketCode());
    byte[] pdf = ticketRenderer.renderPdfPass(ticket, orderNumber);
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"showpass-" + ticket.ticketCode() + ".pdf\"")
        .body(pdf);
  }

  @PostMapping("/api/v1/tickets/{ticketId}/transfer")
  public ResponseEntity<TicketTransferView> initiateTransfer(
      @PathVariable UUID ticketId, @Valid @RequestBody InitiateTransferRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(transferUseCase.initiate(ticketId, request.recipientEmail()));
  }

  @PostMapping("/api/v1/transfers/{transferToken}/accept")
  public ResponseEntity<TicketView> acceptTransfer(@PathVariable String transferToken) {
    return ResponseEntity.ok(transferUseCase.accept(transferToken));
  }

  @DeleteMapping("/api/v1/transfers/{transferId}")
  public ResponseEntity<Void> cancelTransfer(@PathVariable UUID transferId) {
    transferUseCase.cancel(transferId);
    return ResponseEntity.noContent().build();
  }
}
