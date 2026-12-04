package com.showpass.domain.port;

import com.showpass.domain.model.OrderModels.ResaleListingView;
import com.showpass.domain.model.OrderModels.TicketSecretRow;
import com.showpass.domain.model.OrderModels.TicketStatus;
import com.showpass.domain.model.OrderModels.TicketTransferView;
import com.showpass.domain.model.OrderModels.TicketView;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for issued tickets, transfers, and capped resale listings. */
public interface TicketStore {

  record IssueTicketCommand(
      UUID orderId,
      UUID orderItemId,
      UUID ownerUserId,
      UUID showtimeId,
      UUID showSeatId,
      UUID sectionId,
      String sectionName,
      String rowLabel,
      String seatNumber,
      int quantity,
      long faceValueMinor,
      String currency,
      String ticketCode,
      String qrSecret) {}

  void issueTickets(List<IssueTicketCommand> commands);

  List<TicketView> findTicketsForOwner(UUID ownerUserId);

  Optional<TicketView> findTicketView(UUID ticketId);

  Optional<TicketSecretRow> findTicketSecret(UUID ticketId);

  boolean transitionTicketStatus(UUID ticketId, TicketStatus expected, TicketStatus next);

  void refundTicketsForOrder(UUID orderId);

  UUID createTransfer(
      UUID ticketId, UUID fromUserId, String toEmail, String token, Instant expiresAt);

  Optional<TicketTransferView> findTransferByToken(String token);

  Optional<TicketTransferView> findTransferById(UUID transferId);

  boolean acceptTransfer(
      UUID transferId, UUID ticketId, UUID newOwnerUserId, String newQrSecret, Instant now);

  boolean cancelTransfer(UUID transferId, UUID ticketId);

  UUID createResaleListing(
      UUID ticketId,
      UUID sellerUserId,
      UUID showtimeId,
      UUID eventId,
      long originalFaceValueMinor,
      long askingPriceMinor,
      long platformFeeMinor,
      long buyerTotalMinor,
      String currency);

  List<ResaleListingView> findActiveResaleListings(UUID eventId, UUID viewerUserId);

  Optional<ResaleListingView> findResaleListing(UUID listingId, UUID viewerUserId);

  boolean cancelResaleListing(UUID listingId, UUID ticketId);

  boolean completeResalePurchase(
      UUID listingId, UUID ticketId, UUID buyerUserId, String newQrSecret, Instant soldAt);
}
