package com.showpass.application.usecase.seatmap;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.application.service.SeatSelectionStrategyFactory;
import com.showpass.application.usecase.demand.QuotePriceUseCase;
import com.showpass.application.usecase.demand.WaitingRoomService;
import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.EventStatus;
import com.showpass.domain.model.PricingModels.PriceQuote;
import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.HoldAcquisitionPlan;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.model.SeatHoldModels.HoldView;
import com.showpass.domain.model.SeatHoldModels.IdempotencySnapshot;
import com.showpass.domain.model.SeatHoldModels.OutboxEventType;
import com.showpass.domain.model.SeatHoldModels.SeatDeltaItem;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionCommand;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionMode;
import com.showpass.domain.model.SeatHoldModels.SeatStatusView;
import com.showpass.domain.model.SeatHoldModels.ShowtimeSalePolicy;
import com.showpass.domain.model.SeatHoldModels.TicketingPolicySettings;
import com.showpass.domain.model.ShowtimeStatus;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.IdempotencyStore;
import com.showpass.domain.port.PresaleStore;
import com.showpass.domain.port.RealtimeOutboxWriter;
import com.showpass.domain.port.SeatHoldStore;
import com.showpass.domain.port.SeatInventory;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Orchestrates idempotent, limit-enforced, two-layer concurrency-safe seat hold acquisition. */
@Service
public class AcquireHoldUseCase {

  public record AcquireHoldInput(
      UUID showtimeId,
      String idempotencyKey,
      SeatSelectionMode mode,
      List<UUID> seatIds,
      UUID sectionId,
      Integer quantity,
      String tierType,
      boolean accessibleOnly,
      boolean allowSplit,
      String queueAdmissionToken,
      String deviceFingerprint,
      String promoCode,
      String presaleCode) {
    public AcquireHoldInput(
        UUID showtimeId,
        String idempotencyKey,
        SeatSelectionMode mode,
        List<UUID> seatIds,
        UUID sectionId,
        Integer quantity,
        String tierType,
        boolean accessibleOnly,
        boolean allowSplit,
        String queueAdmissionToken,
        String deviceFingerprint,
        String promoCode) {
      this(
          showtimeId,
          idempotencyKey,
          mode,
          seatIds,
          sectionId,
          quantity,
          tierType,
          accessibleOnly,
          allowSplit,
          queueAdmissionToken,
          deviceFingerprint,
          promoCode,
          null);
    }
  }

  private final Authorizer authorizer;
  private final Clock clock;
  private final TicketingPolicySettings settings;
  private final SeatInventory seatInventory;
  private final SeatHoldStore seatHoldStore;
  private final HoldReleaseCoordinator releaseCoordinator;
  private final SeatSelectionStrategyFactory strategyFactory;
  private final RealtimeOutboxWriter outboxWriter;
  private final IdempotencyStore idempotencyStore;
  private final WaitingRoomService waitingRoomService;
  private final QuotePriceUseCase quotePriceUseCase;
  private final PresaleStore presaleStore;
  private final ObjectMapper objectMapper;

  public AcquireHoldUseCase(
      Authorizer authorizer,
      Clock clock,
      TicketingPolicySettings settings,
      SeatInventory seatInventory,
      SeatHoldStore seatHoldStore,
      HoldReleaseCoordinator releaseCoordinator,
      SeatSelectionStrategyFactory strategyFactory,
      RealtimeOutboxWriter outboxWriter,
      IdempotencyStore idempotencyStore,
      WaitingRoomService waitingRoomService,
      QuotePriceUseCase quotePriceUseCase,
      PresaleStore presaleStore,
      ObjectMapper objectMapper) {
    this.authorizer = authorizer;
    this.clock = clock;
    this.settings = settings;
    this.seatInventory = seatInventory;
    this.seatHoldStore = seatHoldStore;
    this.releaseCoordinator = releaseCoordinator;
    this.strategyFactory = strategyFactory;
    this.outboxWriter = outboxWriter;
    this.idempotencyStore = idempotencyStore;
    this.waitingRoomService = waitingRoomService;
    this.quotePriceUseCase = quotePriceUseCase;
    this.presaleStore = presaleStore;
    this.objectMapper = objectMapper;
  }

  @Transactional
  public HoldView execute(AcquireHoldInput input) {
    UUID userId = authorizer.requireCurrentUserId();

    if (input.idempotencyKey() == null || input.idempotencyKey().isBlank()) {
      throw new DomainException(
          ErrorCode.IDEMPOTENCY_KEY_REQUIRED, "Idempotency-Key header is required.");
    }

    String scopedKey = userId + ":hold:" + input.showtimeId() + ":" + input.idempotencyKey().trim();
    String requestHash = hashRequest(input);

    Optional<IdempotencySnapshot> existing = idempotencyStore.find(scopedKey);
    if (existing.isPresent()) {
      IdempotencySnapshot snap = existing.get();
      if (!snap.requestHash().equals(requestHash)) {
        throw new DomainException(
            ErrorCode.IDEMPOTENCY_CONFLICT,
            "Idempotency-Key was already used with a different request payload.");
      }
      return deserializeHold(snap.responseBodyJson());
    }

    ShowtimeSalePolicy policy =
        seatInventory
            .findShowtimePolicy(input.showtimeId())
            .orElseThrow(
                () ->
                    new DomainException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found: " + input.showtimeId()));

    if (policy.showtimeStatus() != ShowtimeStatus.ON_SALE
        || (policy.eventStatus() != EventStatus.ON_SALE
            && policy.eventStatus() != EventStatus.RESCHEDULED)) {
      throw new DomainException(
          ErrorCode.SHOWTIME_NOT_ON_SALE, "This showtime is not currently open for ticket holds.");
    }

    waitingRoomService.verifyAdmissionIfRequired(policy, userId, input.queueAdmissionToken());

    Instant now = clock.now();

    // Release any prior active hold owned by the same user for this showtime so adjusting seat
    // choices does not fail cumulative account limits or conflict with oneself.
    seatHoldStore
        .findActiveByUserAndShowtime(userId, input.showtimeId(), now)
        .ifPresent(
            prior -> releaseCoordinator.transitionAndRelease(prior, HoldStatus.RELEASED, now));

    int requestedCount = resolveRequestedQuantity(input);
    String holdToken = "hld_" + UUID.randomUUID().toString().replace("-", "");
    var presaleLimit =
        presaleStore.enforceSaleWindowAndRedeemIfPresale(
            policy.eventId(), userId, input.presaleCode(), holdToken, requestedCount);

    int perOrderLimit = Math.min(settings.maxSeatsPerOrder(), policy.ticketLimitPerOrder());
    if (presaleLimit.ticketLimitOverride() != null) {
      perOrderLimit = Math.min(perOrderLimit, presaleLimit.ticketLimitOverride());
    }
    if (requestedCount < 1 || requestedCount > perOrderLimit) {
      throw new DomainException(
          ErrorCode.TICKET_LIMIT_EXCEEDED,
          "You can hold up to " + perOrderLimit + " tickets per order for this event.");
    }

    int existingForEvent = seatInventory.countUserTicketsForEvent(userId, policy.eventId(), now);
    if (existingForEvent + requestedCount > settings.maxTicketsPerUserPerEvent()) {
      throw new DomainException(
          ErrorCode.TICKET_LIMIT_EXCEEDED,
          "Maximum limit of "
              + settings.maxTicketsPerUserPerEvent()
              + " tickets per account reached for this event.");
    }

    Instant expiresAt = now.plusSeconds(settings.seatLockTtlSeconds());

    SeatSelectionCommand command =
        new SeatSelectionCommand(
            input.showtimeId(),
            policy.eventId(),
            userId,
            holdToken,
            now,
            expiresAt,
            input.mode(),
            input.seatIds(),
            input.sectionId(),
            input.quantity(),
            input.tierType(),
            input.accessibleOnly(),
            input.allowSplit());

    HoldAcquisitionPlan plan = strategyFactory.get(input.mode()).selectAndLock(command);

    long subtotal =
        plan.items().stream().mapToLong(item -> item.unitPriceMinorUnits() * item.quantity()).sum();
    int ticketCount = plan.items().stream().mapToInt(HeldItemView::quantity).sum();
    PriceQuote priceQuote =
        quotePriceUseCase.buildQuote(policy, userId, subtotal, ticketCount, input.promoCode());

    seatHoldStore.createHold(
        holdToken,
        userId,
        input.showtimeId(),
        plan.splitWarning(),
        expiresAt,
        input.deviceFingerprint(),
        priceQuote,
        plan.items());

    long newVersion = seatInventory.incrementAvailabilityVersion(input.showtimeId());
    List<SeatDeltaItem> deltas = buildDeltas(plan);
    outboxWriter.append(input.showtimeId(), newVersion, plan.outboxType(), deltas);

    HoldView response =
        new HoldView(
            holdToken,
            input.showtimeId(),
            policy.eventId(),
            HoldStatus.ACTIVE,
            expiresAt,
            Math.max(0L, expiresAt.getEpochSecond() - now.getEpochSecond()),
            plan.splitWarning(),
            subtotal,
            policy.currency(),
            priceQuote,
            plan.items());

    idempotencyStore.save(scopedKey, userId, requestHash, 201, serializeHold(response));
    return response;
  }

  private int resolveRequestedQuantity(AcquireHoldInput input) {
    if (input.mode() == SeatSelectionMode.MANUAL) {
      return input.seatIds() == null ? 0 : (int) input.seatIds().stream().distinct().count();
    }
    return input.quantity() == null ? 0 : input.quantity();
  }

  private List<SeatDeltaItem> buildDeltas(HoldAcquisitionPlan plan) {
    if (plan.outboxType() == OutboxEventType.GA_UPDATED) {
      HeldItemView gaItem = plan.items().get(0);
      return List.of(
          new SeatDeltaItem(
              OutboxEventType.GA_UPDATED,
              null,
              null,
              gaItem.sectionId(),
              plan.gaRemaining(),
              SeatStatusView.AVAILABLE));
    }
    return plan.items().stream()
        .map(
            item ->
                new SeatDeltaItem(
                    OutboxEventType.SEAT_LOCKED,
                    item.showSeatId(),
                    item.seatId(),
                    item.sectionId(),
                    null,
                    SeatStatusView.LOCKED))
        .toList();
  }

  private String hashRequest(AcquireHoldInput input) {
    try {
      String canonical = objectMapper.writeValueAsString(input);
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (JsonProcessingException | NoSuchAlgorithmException ex) {
      throw new IllegalStateException("Failed hashing hold request", ex);
    }
  }

  private String serializeHold(HoldView view) {
    try {
      return objectMapper.writeValueAsString(view);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Failed serializing hold response", ex);
    }
  }

  private HoldView deserializeHold(String json) {
    try {
      return objectMapper.readValue(json, HoldView.class);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Failed deserializing cached idempotent hold response", ex);
    }
  }
}
