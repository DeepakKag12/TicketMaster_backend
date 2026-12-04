package com.showpass.application.usecase.orders;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.application.usecase.demand.QuotePriceUseCase;
import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderItemRecord;
import com.showpass.domain.model.PricingModels.PriceQuote;
import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.model.SeatHoldModels.IdempotencySnapshot;
import com.showpass.domain.model.SeatHoldModels.ShowtimeSalePolicy;
import com.showpass.domain.model.SeatHoldModels.StoredHoldRecord;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.IdempotencyStore;
import com.showpass.domain.port.OrderStore;
import com.showpass.domain.port.OrderStore.CreateOrderCommand;
import com.showpass.domain.port.PaymentGateway;
import com.showpass.domain.port.SeatHoldStore;
import com.showpass.domain.port.SeatInventory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates an idempotent checkout order and PaymentIntent from an active seat hold. */
@Service
public class CreateOrderUseCase {

  public record CreateOrderInput(
      String idempotencyKey,
      String holdToken,
      String contactEmail,
      String contactPhone,
      boolean acceptTerms) {}

  private final Authorizer authorizer;
  private final Clock clock;
  private final IdempotencyStore idempotencyStore;
  private final SeatHoldStore seatHoldStore;
  private final SeatInventory seatInventory;
  private final QuotePriceUseCase quotePriceUseCase;
  private final OrderStore orderStore;
  private final PaymentGateway paymentGateway;
  private final ObjectMapper objectMapper;

  public CreateOrderUseCase(
      Authorizer authorizer,
      Clock clock,
      IdempotencyStore idempotencyStore,
      SeatHoldStore seatHoldStore,
      SeatInventory seatInventory,
      QuotePriceUseCase quotePriceUseCase,
      OrderStore orderStore,
      PaymentGateway paymentGateway,
      ObjectMapper objectMapper) {
    this.authorizer = authorizer;
    this.clock = clock;
    this.idempotencyStore = idempotencyStore;
    this.seatHoldStore = seatHoldStore;
    this.seatInventory = seatInventory;
    this.quotePriceUseCase = quotePriceUseCase;
    this.orderStore = orderStore;
    this.paymentGateway = paymentGateway;
    this.objectMapper = objectMapper;
  }

  @Transactional
  public OrderDetail execute(CreateOrderInput input) {
    UUID userId = authorizer.requireCurrentUserId();
    if (input.idempotencyKey() == null || input.idempotencyKey().isBlank()) {
      throw new DomainException(
          ErrorCode.IDEMPOTENCY_KEY_REQUIRED, "Idempotency-Key header is required.");
    }
    if (!input.acceptTerms()) {
      throw new DomainException(
          ErrorCode.VALIDATION_ERROR, "Please accept the ShowPass terms of sale to continue.");
    }

    String scopedKey = userId + ":order:" + input.holdToken() + ":" + input.idempotencyKey().trim();
    String requestHash = hashRequest(input);
    Optional<IdempotencySnapshot> existing = idempotencyStore.find(scopedKey);
    if (existing.isPresent()) {
      IdempotencySnapshot snap = existing.get();
      if (!snap.requestHash().equals(requestHash)) {
        throw new DomainException(
            ErrorCode.IDEMPOTENCY_CONFLICT,
            "Idempotency-Key was already used with a different checkout payload.");
      }
      UUID existingOrderId = UUID.fromString(snap.responseBodyJson().replace("\"", ""));
      return orderStore
          .findOrderDetail(existingOrderId)
          .orElseThrow(() -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Order not found."));
    }

    StoredHoldRecord hold =
        seatHoldStore
            .findByToken(input.holdToken().trim())
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Seat hold not found."));
    authorizer.requireOwnershipOrAdmin(hold.userId());

    Instant now = clock.now();
    if (hold.status() != HoldStatus.ACTIVE || !hold.expiresAt().isAfter(now)) {
      throw new DomainException(
          ErrorCode.HOLD_EXPIRED, "Your seat hold has expired. Please select seats again.");
    }

    ShowtimeSalePolicy policy =
        seatInventory
            .findShowtimePolicy(hold.showtimeId())
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found."));

    long subtotal =
        hold.items().stream().mapToLong(i -> i.unitPriceMinorUnits() * i.quantity()).sum();
    int ticketCount = hold.items().stream().mapToInt(HeldItemView::quantity).sum();
    PriceQuote quote =
        quotePriceUseCase.buildQuote(policy, userId, subtotal, ticketCount, hold.promoCode());

    List<OrderItemRecord> orderItems =
        hold.items().stream()
            .map(
                i ->
                    new OrderItemRecord(
                        null,
                        null,
                        i.showSeatId(),
                        i.sectionId(),
                        i.sectionName(),
                        i.rowLabel(),
                        i.seatNumber(),
                        i.quantity(),
                        i.unitPriceMinorUnits(),
                        i.currency()))
            .toList();

    String orderNumber =
        "SP"
            + String.valueOf(Math.abs(UUID.randomUUID().getLeastSignificantBits())).substring(0, 8);
    UUID orderId =
        orderStore.createOrderWithItems(
            new CreateOrderCommand(
                orderNumber,
                userId,
                hold.showtimeId(),
                hold.holdId(),
                quote.currency(),
                quote.baseSubtotalMinorUnits(),
                quote.dynamicAdjustmentMinorUnits(),
                quote.totalFeesMinorUnits(),
                quote.taxMinorUnits(),
                quote.discountMinorUnits(),
                quote.grandTotalMinorUnits(),
                quote.promoCode(),
                input.contactEmail().trim(),
                input.contactPhone().trim(),
                orderItems));

    var intent =
        paymentGateway.createIntent(
            orderId, quote.grandTotalMinorUnits(), quote.currency(), input.idempotencyKey().trim());
    orderStore.attachPaymentIntent(
        orderId,
        paymentGateway.providerName(),
        intent.providerIntentId(),
        intent.clientSecret(),
        quote.grandTotalMinorUnits(),
        quote.currency());

    idempotencyStore.save(scopedKey, userId, requestHash, 201, "\"" + orderId + "\"");
    return orderStore
        .findOrderDetail(orderId)
        .orElseThrow(() -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Order not found."));
  }

  private String hashRequest(CreateOrderInput input) {
    try {
      byte[] bytes = objectMapper.writeValueAsBytes(input);
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
      return HexFormat.of().formatHex(digest);
    } catch (JsonProcessingException | NoSuchAlgorithmException ex) {
      return input.holdToken() + ":" + input.contactEmail();
    }
  }
}
