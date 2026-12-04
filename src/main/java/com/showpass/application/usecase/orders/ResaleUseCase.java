package com.showpass.application.usecase.orders;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.OrderModels.ResaleListingView;
import com.showpass.domain.model.OrderModels.ResaleStatus;
import com.showpass.domain.model.OrderModels.TicketSecretRow;
import com.showpass.domain.model.OrderModels.TicketStatus;
import com.showpass.domain.model.OrderModels.TicketView;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.PaymentGateway;
import com.showpass.domain.port.TicketQrSigner;
import com.showpass.domain.port.TicketStore;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Capped fan-to-fan resale marketplace (max 110% of face value, atomic purchase). */
@Service
public class ResaleUseCase {

  private static final BigDecimal CAP_MULTIPLIER = BigDecimal.valueOf(1.10d);
  private static final BigDecimal FEE_RATE = BigDecimal.valueOf(0.05d);

  private final TicketStore ticketStore;
  private final TicketQrSigner qrSigner;
  private final PaymentGateway paymentGateway;
  private final Authorizer authorizer;
  private final Clock clock;

  public ResaleUseCase(
      TicketStore ticketStore,
      TicketQrSigner qrSigner,
      PaymentGateway paymentGateway,
      Authorizer authorizer,
      Clock clock) {
    this.ticketStore = ticketStore;
    this.qrSigner = qrSigner;
    this.paymentGateway = paymentGateway;
    this.authorizer = authorizer;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<ResaleListingView> listActive(UUID eventId) {
    UUID viewer = authorizer.currentPrincipal().map(p -> p.userId()).orElse(null);
    return ticketStore.findActiveResaleListings(eventId, viewer);
  }

  @Transactional
  public ResaleListingView createListing(UUID ticketId, long askingPriceMinor) {
    UUID sellerId = authorizer.requireCurrentUserId();
    TicketSecretRow ticket =
        ticketStore
            .findTicketSecret(ticketId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Ticket not found."));
    authorizer.requireOwnershipOrAdmin(ticket.ownerUserId());
    if (ticket.status() != TicketStatus.ACTIVE) {
      throw new DomainException(
          ErrorCode.CONFLICT, "Only active tickets can be listed for resale.");
    }

    long maxAllowed =
        BigDecimal.valueOf(ticket.faceValueMinorUnits())
            .multiply(CAP_MULTIPLIER)
            .setScale(0, RoundingMode.HALF_UP)
            .longValue();
    if (askingPriceMinor > maxAllowed) {
      throw new DomainException(
          ErrorCode.RESALE_PRICE_CAP_EXCEEDED,
          "Asking price cannot exceed 110% of face value (max ₹"
              + String.format("%.0f", maxAllowed / 100.0)
              + ").");
    }

    if (!ticketStore.transitionTicketStatus(
        ticketId, TicketStatus.ACTIVE, TicketStatus.RESALE_LISTED)) {
      throw new DomainException(ErrorCode.CONFLICT, "Ticket is no longer active.");
    }

    long platformFee =
        BigDecimal.valueOf(askingPriceMinor)
            .multiply(FEE_RATE)
            .setScale(0, RoundingMode.HALF_UP)
            .longValue();
    long buyerTotal = askingPriceMinor + platformFee;

    UUID listingId =
        ticketStore.createResaleListing(
            ticketId,
            sellerId,
            ticket.showtimeId(),
            ticket.eventId(),
            ticket.faceValueMinorUnits(),
            askingPriceMinor,
            platformFee,
            buyerTotal,
            ticket.currency());

    return ticketStore
        .findResaleListing(listingId, sellerId)
        .orElseThrow(() -> new IllegalStateException("Listing not created"));
  }

  @Transactional
  public void cancelListing(UUID listingId) {
    UUID currentUser = authorizer.requireCurrentUserId();
    ResaleListingView listing =
        ticketStore
            .findResaleListing(listingId, currentUser)
            .orElseThrow(
                () ->
                    new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Resale listing not found."));
    authorizer.requireOwnershipOrAdmin(listing.sellerUserId());
    if (!ticketStore.cancelResaleListing(listingId, listing.ticketId())) {
      throw new DomainException(ErrorCode.CONFLICT, "Resale listing is no longer active.");
    }
  }

  @Transactional
  public TicketView purchaseListing(UUID listingId, String idempotencyKey) {
    UUID buyerId = authorizer.requireCurrentUserId();
    ResaleListingView listing =
        ticketStore
            .findResaleListing(listingId, buyerId)
            .orElseThrow(
                () ->
                    new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Resale listing not found."));
    if (listing.status() != ResaleStatus.ACTIVE) {
      throw new DomainException(ErrorCode.CONFLICT, "This resale listing has already been sold.");
    }
    if (listing.sellerUserId().equals(buyerId)) {
      throw new DomainException(
          ErrorCode.BUSINESS_RULE_VIOLATION, "You cannot purchase your own resale listing.");
    }

    var intent =
        paymentGateway.createIntent(
            listingId, listing.buyerTotalMinorUnits(), listing.currency(), idempotencyKey);
    var confirmed = paymentGateway.confirmIntent(intent.providerIntentId(), "SUCCEEDED");
    if (!confirmed.succeeded()) {
      throw new DomainException(ErrorCode.PAYMENT_FAILED, "Resale payment failed.");
    }

    String newSecret = qrSigner.generateSecret();
    boolean sold =
        ticketStore.completeResalePurchase(
            listingId, listing.ticketId(), buyerId, newSecret, clock.now());
    if (!sold) {
      throw new DomainException(
          ErrorCode.CONFLICT, "This resale ticket was just purchased by another fan.");
    }
    return ticketStore
        .findTicketView(listing.ticketId())
        .orElseThrow(() -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Ticket not found."));
  }
}
